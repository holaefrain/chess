package server.websocket;

import chess.InvalidMoveException;
import com.google.gson.Gson;
import dataaccess.DataAccessException;
import io.javalin.websocket.WsConfig;
import org.eclipse.jetty.websocket.api.Session;
import service.ConnectResult;
import service.GameplayService;
import service.MoveResult;
import service.exception.BadRequestException;
import service.exception.UnauthorizedException;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

//turns websocket text into service calls and decides who hears the result
public class WebSocketHandler {
    private static final Gson GSON = new Gson();

    private final GameplayService service;
    private final ConnectionManager connections = new ConnectionManager();

    public WebSocketHandler(GameplayService service) {
        this.service = service;
    }

    public void configure(WsConfig ws) {
        //jetty closes idle sockets, so pings keep a player who is thinking connected
        ws.onConnect(ctx -> ctx.enableAutomaticPings());
        ws.onMessage(ctx -> handle(ctx.session, ctx.message()));
        ws.onClose(ctx -> connections.remove(ctx.session));
    }

    //one command at a time, so two moves never race on a game or a socket
    private synchronized void handle(Session session, String json) {
        try {
            dispatch(session, json);
        } catch (Exception ex) {
            //only the sender hears about a failed command
            connections.send(session, new ErrorMessage(errorText(ex)));
        }
    }

    private void dispatch(Session session, String json)
            throws UnauthorizedException, BadRequestException, InvalidMoveException, DataAccessException {
        UserGameCommand command = GSON.fromJson(json, UserGameCommand.class);
        if (command == null || command.getCommandType() == null || command.getGameID() == null) {
            throw new BadRequestException();
        }
        switch (command.getCommandType()) {
            case CONNECT -> connect(session, command);
            case MAKE_MOVE -> makeMove(session, GSON.fromJson(json, MakeMoveCommand.class));
            case LEAVE -> leave(session, command);
            case RESIGN -> resign(command);
        }
    }

    private void connect(Session session, UserGameCommand command)
            throws UnauthorizedException, BadRequestException, DataAccessException {
        int gameID = command.getGameID();
        ConnectResult result = service.connect(command.getAuthToken(), gameID);
        connections.add(session, gameID);
        connections.send(session, new LoadGameMessage(result.game()));
        connections.broadcastExcept(gameID, session, new NotificationMessage(result.notification()));
    }

    private void makeMove(Session session, MakeMoveCommand command)
            throws UnauthorizedException, BadRequestException, InvalidMoveException, DataAccessException {
        int gameID = command.getGameID();
        MoveResult result = service.makeMove(command.getAuthToken(), gameID, command.getMove());
        connections.broadcast(gameID, new LoadGameMessage(result.game()));
        connections.broadcastExcept(gameID, session, new NotificationMessage(result.moveNotification()));
        //check, checkmate and stalemate matter to the mover too, so nobody is excluded
        if (result.outcomeNotification() != null) {
            connections.broadcast(gameID, new NotificationMessage(result.outcomeNotification()));
        }
    }

    //the resigning player is told as well, so nobody is excluded
    private void resign(UserGameCommand command)
            throws UnauthorizedException, BadRequestException, DataAccessException {
        int gameID = command.getGameID();
        String notification = service.resign(command.getAuthToken(), gameID);
        connections.broadcast(gameID, new NotificationMessage(notification));
    }

    //the leaver is removed first, so the broadcast reaches only the people still there
    private void leave(Session session, UserGameCommand command)
            throws UnauthorizedException, BadRequestException, DataAccessException {
        int gameID = command.getGameID();
        String notification = service.leave(command.getAuthToken(), gameID);
        connections.remove(session);
        connections.broadcast(gameID, new NotificationMessage(notification));
    }

    //every error must contain the word Error, whatever raised it
    private static String errorText(Exception ex) {
        String message = ex.getMessage();
        if (message == null) {
            return "Error: bad request";
        }
        return message.startsWith("Error") ? message : "Error: " + message;
    }
}
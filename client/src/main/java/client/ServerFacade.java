package client;

import chess.ChessGame;
import chess.ChessMove;
import model.AuthData;
import model.GameData;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.commmands.UserGameCommand.CommandType;

import java.util.List;

//single doorway to the server; callers never learn which protocol a call uses
public class ServerFacade {
    private final HttpCommunicator http;

    private final String websocketUrl;

    //open only while the user is inside a game
    private WebsocketCommunicator websocket;
    
    public ServerFacade(int port) {
        http = new HttpCommunicator("http://localhost:" + port);
        websocketUrl = "ws://localhost:" + port + "/ws";
    }

    public void clear() throws ResponseException {
        http.send("DELETE", "/db", null, null, null);
    }

    public AuthData register(String username, String password, String email) throws ResponseException {
        RegisterRequest body = new RegisterRequest(username, password, email);
        return http.send("POST", "/user", null, body, AuthData.class);
    }

    public AuthData login(String username, String password) throws ResponseException {
        LoginRequest body = new LoginRequest(username, password);
        return http.send("POST", "/session", null, body, AuthData.class);
    }

    public void logout(String authToken) throws ResponseException {
        http.send("DELETE", "/session", authToken, null, null);
    }

    public int createGame(String authToken, String gameName) throws ResponseException {
        CreateGameRequest body = new CreateGameRequest(gameName);
        return http.send("POST", "/game", authToken, body, CreateGameResult.class).gameID();
    }

    public List<GameData> listGames(String authToken) throws ResponseException {
        return http.send("GET", "/game", authToken, null, ListGamesResult.class).games();
    }

    public void joinGame(String authToken, int gameID, ChessGame.TeamColor color) throws ResponseException {
        JoinGameRequest body = new JoinGameRequest(color.name(), gameID);
        http.send("PUT", "/game", authToken, body, null);
    }

    //the observer hears every message the server pushes for this game
    public void connectToGame(String authToken, int gameID, ServerMessageObserver observer)
            throws ResponseException {
        websocket = new WebsocketCommunicator(websocketUrl, observer);
        websocket.send(new UserGameCommand(CommandType.CONNECT, authToken, gameID));
    }

    public void makeMove(String authToken, int gameID, ChessMove move) throws ResponseException {
        websocket.send(new MakeMoveCommand(authToken, gameID, move));
    }

    public void resign(String authToken, int gameID) throws ResponseException {
        websocket.send(new UserGameCommand(CommandType.RESIGN, authToken, gameID));
    }

    //the server stops sending to this client first, then the socket is closed
    public void leaveGame(String authToken, int gameID) throws ResponseException {
        websocket.send(new UserGameCommand(CommandType.LEAVE, authToken, gameID));
        websocket.close();
    }

    private record RegisterRequest(String username, String password, String email) {
    }
    private record LoginRequest(String username, String password) {
    }
    private record CreateGameRequest(String gameName) {
    }
    private record CreateGameResult(int gameID) {
    }
    private record ListGamesResult(List<GameData> games) {
    }
    private record JoinGameRequest(String playerColor, int gameID) {
    }
}

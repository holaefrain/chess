package ui;

import chess.ChessGame;
import client.ResponseException;
import client.ServerFacade;
import client.ServerMessageObserver;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.util.function.Consumer;

//one game being played or watched: sends in-game commands and shows what the server pushes
public class GameplayClient implements ServerMessageObserver {
    private static final String NOT_LOADED = "The board has not arrived yet. Try again in a moment.";

    private final ServerFacade facade;
    private final String authToken;
    private final int gameID;

    //null for observers, who watch from white's side and cannot move or resign
    private final ChessGame.TeamColor playerColor;
    private final Consumer<String> display;

    //written by the websocket thread and read by the input thread
    private volatile ChessGame game;
    private boolean left;

    public GameplayClient(ServerFacade facade, String authToken, int gameID,
                          ChessGame.TeamColor playerColor, Consumer<String> display) {
        this.facade = facade;
        this.authToken = authToken;
        this.gameID = gameID;
        this.playerColor = playerColor;
        this.display = display;
    }

    //the board is drawn when the server answers with the game
    public void connect() throws ResponseException {
        facade.connectToGame(authToken, gameID, this);
    }

    public boolean hasLeft() {
        return left;
    }

    public String eval(String command, String[] params) throws ResponseException {
        return switch (command) {
            case "help" -> help();
            case "redraw" -> redraw();
            case "leave" -> leave();
            default -> ChessClient.UNKNOWN_COMMAND;
        };
    }

    //called on the websocket thread whenever the server pushes something
    @Override
    public void notify(ServerMessage message) {
        switch (message) {
            case LoadGameMessage load -> {
                game = load.getGame();
                display.accept(drawBoard(load.getGame()));
            }
            case NotificationMessage note ->
                    display.accept(colored(EscapeSequences.SET_TEXT_COLOR_MAGENTA, note.getMessage()));
            case ErrorMessage error ->
                    display.accept(colored(EscapeSequences.SET_TEXT_COLOR_RED, error.getErrorMessage()));
            default -> display.accept("The server sent a message this client does not understand.");
        }
    }

    private String redraw() {
        ChessGame current = game;
        return current == null ? NOT_LOADED : drawBoard(current);
    }

    private String leave() throws ResponseException {
        //marked first so a dead server can never trap the user inside a game
        left = true;
        facade.leaveGame(authToken, gameID);
        return "You left the game.";
    }

    private String drawBoard(ChessGame current) {
        return BoardRenderer.render(current.getBoard(), perspective()) + caption(current);
    }

    private ChessGame.TeamColor perspective() {
        return playerColor == ChessGame.TeamColor.BLACK ? ChessGame.TeamColor.BLACK : ChessGame.TeamColor.WHITE;
    }

    private static String caption(ChessGame current) {
        if (current.isGameOver()) {
            return "The game is over.";
        }
        return current.getTeamTurn() == ChessGame.TeamColor.WHITE ? "White to move." : "Black to move.";
    }

    private static String colored(String color, String text) {
        return color + text + EscapeSequences.RESET_TEXT_COLOR;
    }

    private static String help() {
        return String.join("\n",
                ChessClient.helpLine("redraw", "draw the board again"),
                ChessClient.helpLine("leave", "leave the game and go back to the menu"),
                ChessClient.helpLine("help", "show these commands"));
    }
}

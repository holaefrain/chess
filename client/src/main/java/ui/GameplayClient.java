package ui;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import client.ResponseException;
import client.ServerFacade;
import client.ServerMessageObserver;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;
import java.util.Collection;
import java.util.List;

import java.util.function.Consumer;

//one game being played or watched: sends in-game commands and shows what the server pushes
public class GameplayClient implements ServerMessageObserver {
    private static final String NOT_LOADED = "The board has not arrived yet. Try again in a moment.";

    private static final String MOVE_USAGE =
            "Usage: move <FROM> <TO> [QUEEN|ROOK|BISHOP|KNIGHT], for example: move e2 e4";
    private static final int FIRST_ROW = 1;
    private static final int LAST_ROW = 8;

    private final ServerFacade facade;
    private final String authToken;
    private final int gameID;

    //null for observers, who watch from white's side and cannot move or resign
    private final ChessGame.TeamColor playerColor;
    private final Consumer<String> display;

    //written by the websocket thread and read by the input thread
    private volatile ChessGame game;
    private boolean confirmingResign;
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
        //the line after resign is the answer to the confirmation, not a command
        if (confirmingResign) {
            return confirmResign(command);
        }
        return switch (command) {
            case "help" -> help();
            case "redraw" -> redraw();
            case "move" -> move(params);
            case "highlight" -> highlight(params);
            case "resign" -> askToResign();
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

    //the server checks legality; the board redraws when it accepts the move
    private String move(String[] params) throws ResponseException {
        if (playerColor == null) {
            return "Observers cannot move pieces.";
        }
        ChessMove move = parseMove(params);
        if (move == null) {
            return MOVE_USAGE;
        }
        if (missingPromotion(move)) {
            return "That pawn will promote. Add a piece, for example: move "
                    + move.getStartPosition() + " " + move.getEndPosition() + " queen";
        }
        facade.makeMove(authToken, gameID, move);
        return "Sent " + move.getStartPosition() + " to " + move.getEndPosition() + ".";
    }

    //null when the squares or the promotion piece cannot be read
    private static ChessMove parseMove(String[] params) {
        if (params.length < 2 || params.length > 3) {
            return null;
        }
        ChessPosition from = parsePosition(params[0]);
        ChessPosition to = parsePosition(params[1]);
        ChessPiece.PieceType promotion = params.length == 3 ? parsePromotion(params[2]) : null;
        boolean badPromotion = params.length == 3 && promotion == null;
        if (from == null || to == null || badPromotion) {
            return null;
        }
        return new ChessMove(from, to, promotion);
    }

    //null unless the text is a letter a-h followed by a digit 1-8
    private static ChessPosition parsePosition(String text) {
        if (text.length() != 2) {
            return null;
        }
        int col = Character.toLowerCase(text.charAt(0)) - 'a' + 1;
        int row = text.charAt(1) - '0';
        ChessPosition position = new ChessPosition(row, col);
        return position.isOnBoard() ? position : null;
    }

    private static ChessPiece.PieceType parsePromotion(String text) {
        return switch (text.toUpperCase()) {
            case "QUEEN", "Q" -> ChessPiece.PieceType.QUEEN;
            case "ROOK", "R" -> ChessPiece.PieceType.ROOK;
            case "BISHOP", "B" -> ChessPiece.PieceType.BISHOP;
            case "KNIGHT", "N" -> ChessPiece.PieceType.KNIGHT;
            default -> null;
        };
    }

    //without this the server would only say the move is illegal, which hides the real reason
    private boolean missingPromotion(ChessMove move) {
        ChessGame current = game;
        if (current == null || move.getPromotionPiece() != null) {
            return false;
        }
        ChessPiece piece = current.getBoard().getPiece(move.getStartPosition());
        int row = move.getEndPosition().getRow();
        boolean pawn = piece != null && piece.getPieceType() == ChessPiece.PieceType.PAWN;
        return pawn && (row == FIRST_ROW || row == LAST_ROW);
    }

    private String askToResign() {
        if (playerColor == null) {
            return "Observers cannot resign.";
        }
        confirmingResign = true;
        return "Resign and forfeit the game? Type yes to confirm, anything else to cancel.";
    }

    private String confirmResign(String answer) throws ResponseException {
        confirmingResign = false;
        if (!answer.equals("yes") && !answer.equals("y")) {
            return "Resignation cancelled.";
        }
        facade.resign(authToken, gameID);
        return "Resignation sent.";
    }

    private String highlight(String[] params) {
        ChessGame current = game;
        if (current == null) {
            return NOT_LOADED;
        }
        ChessPosition position = params.length == 1 ? parsePosition(params[0]) : null;
        if (position == null) {
            return "Usage: highlight <SQUARE>, for example: highlight e2";
        }
        Collection<ChessMove> moves = current.validMoves(position);
        if (moves == null) {
            return "There is no piece on " + position + ".";
        }
        List<ChessPosition> targets = moves.stream().map(ChessMove::getEndPosition).toList();
        return BoardRenderer.render(current.getBoard(), perspective(), position, targets);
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
                ChessClient.helpLine("move <FROM> <TO> [PIECE]", "move a piece, e.g. move e7 e8 queen"),
                ChessClient.helpLine("highlight <SQUARE>", "show the legal moves for the piece on a square"),
                ChessClient.helpLine("resign", "forfeit the game; you stay in it to watch"),
                ChessClient.helpLine("redraw", "draw the board again"),
                ChessClient.helpLine("leave", "leave the game and go back to the menu"),
                ChessClient.helpLine("help", "show these commands"));
    }
}

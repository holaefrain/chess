package service;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.InvalidMoveException;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import model.GameData;
import service.exception.BadRequestException;
import service.exception.UnauthorizedException;

//rules for a game in progress; says what happened but never who should hear it
public class GameplayService {
    private final GameDAO gameDAO;
    private final Authenticator authenticator;

    public GameplayService(GameDAO gameDAO, AuthDAO authDAO) {
        this.gameDAO = gameDAO;
        this.authenticator = new Authenticator(authDAO);
    }

    public ConnectResult connect(String authToken, int gameID)
            throws UnauthorizedException, BadRequestException, DataAccessException {
        String username = authenticator.authenticate(authToken).username();
        GameData data = findGame(gameID);
        String notification = username + " joined the game as " + roleOf(username, data) + ".";
        return new ConnectResult(data.game(), notification);
    }

    public MoveResult makeMove(String authToken, int gameID, ChessMove move)
            throws UnauthorizedException, BadRequestException, InvalidMoveException, DataAccessException {
        String username = authenticator.authenticate(authToken).username();
        GameData data = findGame(gameID);
        ChessGame game = data.game();
        requireInProgress(game);
        requireTurn(username, data);
        if (move == null || move.getStartPosition() == null || move.getEndPosition() == null) {
            throw new BadRequestException("Error: no move was given");
        }
        game.makeMove(move);
        String outcome = settleOutcome(game, data);
        //saved after settling so a finished game is stored as finished
        gameDAO.updateGame(data);
        return new MoveResult(game, username + " moved " + describe(move) + ".", outcome);
    }

    public String resign(String authToken, int gameID)
            throws UnauthorizedException, BadRequestException, DataAccessException {
        String username = authenticator.authenticate(authToken).username();
        GameData data = findGame(gameID);
        if (!isPlayer(username, data)) {
            throw new BadRequestException("Error: observers cannot resign");
        }
        requireInProgress(data.game());
        data.game().endGame();
        gameDAO.updateGame(data);
        return username + " resigned. The game is over.";
    }

    public String leave(String authToken, int gameID)
            throws UnauthorizedException, BadRequestException, DataAccessException {
        String username = authenticator.authenticate(authToken).username();
        GameData data = findGame(gameID);
        if (isPlayer(username, data)) {
            gameDAO.updateGame(withoutPlayer(username, data));
        }
        return username + " left the game.";
    }

    private GameData findGame(int gameID) throws BadRequestException, DataAccessException {
        GameData data = gameDAO.getGame(gameID);
        if (data == null) {
            throw new BadRequestException("Error: that game does not exist");
        }
        return data;
    }

    //a seat holder is named by color; everyone else is watching
    private static String roleOf(String username, GameData data) {
        if (username.equals(data.whiteUsername())) {
            return "white";
        }
        if (username.equals(data.blackUsername())) {
            return "black";
        }
        return "an observer";
    }

    private static void requireInProgress(ChessGame game) throws BadRequestException {
        if (game.isGameOver()) {
            throw new BadRequestException("Error: the game is over");
        }
    }

    //observers hold no seat, so they are never the player to move
    private static void requireTurn(String username, GameData data) throws BadRequestException {
        if (!isPlayer(username, data)) {
            throw new BadRequestException("Error: observers cannot move pieces");
        }
        if (!username.equals(seatHolder(data.game().getTeamTurn(), data))) {
            throw new BadRequestException("Error: it is not your turn");
        }
    }

    private static boolean isPlayer(String username, GameData data) {
        return username.equals(data.whiteUsername()) || username.equals(data.blackUsername());
    }

    private static String seatHolder(ChessGame.TeamColor color, GameData data) {
        return color == ChessGame.TeamColor.WHITE ? data.whiteUsername() : data.blackUsername();
    }

    //ends the game on checkmate or stalemate; returns what to announce, or null for nothing
    private static String settleOutcome(ChessGame game, GameData data) {
        ChessGame.TeamColor next = game.getTeamTurn();
        String player = playerLabel(next, data);
        if (game.isInCheckmate(next)) {
            game.endGame();
            return player + " is in checkmate. The game is over.";
        }
        if (game.isInStalemate(next)) {
            game.endGame();
            return player + " has no legal moves. The game ends in stalemate.";
        }
        return game.isInCheck(next) ? player + " is in check." : null;
    }

    //falls back to the color when the seat is empty because that player left
    private static String playerLabel(ChessGame.TeamColor color, GameData data) {
        String username = seatHolder(color, data);
        return username == null ? color.name().toLowerCase() : username;
    }

    private static String describe(ChessMove move) {
        String squares = move.getStartPosition() + " to " + move.getEndPosition();
        ChessPiece.PieceType promotion = move.getPromotionPiece();
        return promotion == null ? squares : squares + ", promoting to " + promotion.name().toLowerCase();
    }

    //records are immutable, so freeing a seat means building a copy without that name
    private static GameData withoutPlayer(String username, GameData data) {
        String white = username.equals(data.whiteUsername()) ? null : data.whiteUsername();
        String black = username.equals(data.blackUsername()) ? null : data.blackUsername();
        return new GameData(data.gameID(), white, black, data.gameName(), data.game());
    }
}

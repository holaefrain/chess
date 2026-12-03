package service;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.InvalidMoveException;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import model.GameData;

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

    
}
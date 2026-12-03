package service;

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
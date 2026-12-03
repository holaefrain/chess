package service;

import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import model.AuthData;
import service.exception.UnauthorizedException;

//the one place that decides whether a token belongs to a logged-in user
class Authenticator {
    private final AuthDAO authDAO;

    Authenticator(AuthDAO authDAO) {
        this.authDAO = authDAO;
    }

    AuthData authenticate(String authToken) throws UnauthorizedException, DataAccessException {
        AuthData auth = authToken == null ? null : authDAO.getAuth(authToken);
        if (auth == null) {
            throw new UnauthorizedException();
        }
        return auth;
    }
}
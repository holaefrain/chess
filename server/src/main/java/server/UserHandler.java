package server;

import dataaccess.DataAccessException;
import io.javalin.http.Context;
import service.LoginRequest;
import service.RegisterRequest;
import service.UserService;
import service.exception.AlreadyTakenException;
import service.exception.BadRequestException;
import service.exception.UnauthorizedException;

public class UserHandler {
    private final UserService userService;

    public UserHandler(UserService userService) {
        this.userService = userService;
    }

    // POST /user
    public void register(Context ctx)
            throws BadRequestException, AlreadyTakenException, DataAccessException {
        RegisterRequest request = HandlerUtil.readBody(ctx, RegisterRequest.class);
        HandlerUtil.send(ctx, userService.register(request));
    }

    // POST /session
    public void login(Context ctx)
            throws BadRequestException, UnauthorizedException, DataAccessException {
        LoginRequest request = HandlerUtil.readBody(ctx, LoginRequest.class);
        HandlerUtil.send(ctx, userService.login(request));
    }

    // DELETE /session
    public void logout(Context ctx) throws UnauthorizedException, DataAccessException {
        userService.logout(HandlerUtil.authToken(ctx));
        HandlerUtil.sendEmpty(ctx);
    }
}

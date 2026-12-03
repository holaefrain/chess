package service;

import dataaccess.AuthDAO;
import dataaccess.MemoryAuthDAO;
import dataaccess.MemoryUserDAO;
import dataaccess.UserDAO;
import service.exception.AlreadyTakenException;
import service.exception.BadRequestException;
import service.exception.UnauthorizedException;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

public class UserServiceTests {
    private UserDAO userDAO;
    private AuthDAO authDAO;
    private UserService service;

    private final RegisterRequest validRegister = new RegisterRequest("alex", "pw" , "a@email.com");

    //fresh DAOs for every test so nothing leaks
    @BeforeEach
    void setUp() {
        userDAO = new MemoryUserDAO();
        authDAO = new MemoryAuthDAO();
        service = new UserService(userDAO, authDAO);
    }

    //tests
    @Test
    void registerSuccess() throws Exception {
        AuthResult result = service.register(validRegister);

        Assertions.assertEquals("alex", result.username());
        Assertions.assertNotNull(result.authToken());
        //check the stores not just return values
        Assertions.assertNotNull(userDAO.getUser("alex"));
        Assertions.assertNotNull(authDAO.getAuth(result.authToken()));
    }

    //duplicate username
    @Test
    void registerDuplicateUsernameThrowsAlreadyTaken() throws Exception {
        service.register(validRegister);

        Assertions.assertThrows(AlreadyTakenException.class, () -> service.register(validRegister));
    }

    //missing fields
    @Test
    void registerMissingFieldThrowsBadRequest() {
        //each required field missing in order
        Assertions.assertThrows(BadRequestException.class, () -> service.register(new RegisterRequest("alex", null, "a@email.com")));
        Assertions.assertThrows(BadRequestException.class, () -> service.register(new RegisterRequest(null, "pw", "a@email.com")));
        Assertions.assertThrows(BadRequestException.class, () -> service.register(new RegisterRequest("alex", "pw", "")));
        Assertions.assertThrows(BadRequestException.class, () -> service.register(null));
    }

    //password is hashed before it reaches the DAO
    @Test
    void registerStoresHashedPassword() throws Exception {
        service.register(validRegister);

        String stored = userDAO.getUser("alex").password();
        Assertions.assertNotEquals("pw", stored);
        Assertions.assertTrue(BCrypt.checkpw("pw", stored));
    }

    //login success
    @Test
    void loginSuccess() throws Exception {
        service.register(validRegister);

        AuthResult result = service.login(new LoginRequest("alex", "pw"));

        Assertions.assertEquals("alex", result.username());
        Assertions.assertNotNull(authDAO.getAuth(result.authToken()));
    }

    //login token
    @Test
    void loginIssuesUniqueTokens() throws Exception {
        service.register(validRegister);

        AuthResult first = service.login(new LoginRequest("alex", "pw"));
        AuthResult second = service.login(new LoginRequest("alex", "pw"));

        // two logins, two tokens, both valid
        Assertions.assertNotEquals(first.authToken(), second.authToken());
        Assertions.assertNotNull(authDAO.getAuth(first.authToken()));
        Assertions.assertNotNull(authDAO.getAuth(second.authToken()));
    }

    //wrong password
    @Test
    void loginWrongPasswordThrowsUnauthorized() throws Exception {
        service.register(validRegister);

        Assertions.assertThrows(UnauthorizedException.class,
                () -> service.login(new LoginRequest("alex", "wrong")));
    }

    //unknown user
    @Test
    void loginUnknownUserThrowsUnauthorized() {
        Assertions.assertThrows(UnauthorizedException.class,
                () -> service.login(new LoginRequest("nobody", "pw")));
    }

    //missing field
    @Test
    void loginMissingFieldThrowsBadRequest() {
        Assertions.assertThrows(BadRequestException.class,
                () -> service.login(new LoginRequest(null, "pw")));
        Assertions.assertThrows(BadRequestException.class,
                () -> service.login(new LoginRequest("alex", null)));
        Assertions.assertThrows(BadRequestException.class, () -> service.login(null));
    }

    //logout success
    @Test
    void logoutSuccess() throws Exception {
        AuthResult result = service.register(validRegister);

        service.logout(result.authToken());

        // Token is gone from the store
        Assertions.assertNull(authDAO.getAuth(result.authToken()));
    }

    //login twice throws
    @Test
    void logoutTwiceThrowsUnauthorized() throws Exception {
        AuthResult result = service.register(validRegister);
        service.logout(result.authToken());

        Assertions.assertThrows(UnauthorizedException.class, () -> service.logout(result.authToken()));
    }

    //
    @Test
    void logoutBadTokenThrowsUnauthorized() {
        Assertions.assertThrows(UnauthorizedException.class, () -> service.logout("not-a-token"));
        Assertions.assertThrows(UnauthorizedException.class, () -> service.logout(null));
    }

}

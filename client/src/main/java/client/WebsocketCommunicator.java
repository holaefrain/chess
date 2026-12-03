package client;

import com.google.gson.Gson;
import jakarta.websocket.ContainerProvider;
import jakarta.websocket.DeploymentException;
import jakarta.websocket.Endpoint;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.MessageHandler;
import jakarta.websocket.Session;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;

//only class that knows gameplay travels over a websocket as JSON
class WebsocketCommunicator extends Endpoint {
    private static final Gson GSON = new Gson();

    private final ServerMessageObserver observer;
    private final Session session;

    WebsocketCommunicator(String url, ServerMessageObserver observer) throws ResponseException {
        this.observer = observer;
        try {
            session = ContainerProvider.getWebSocketContainer().connectToServer(this, URI.create(url));
        } catch (DeploymentException | IOException ex) {
            throw new ResponseException(ResponseException.Reason.UNREACHABLE);
        }
    }

    //the handler must be an anonymous class; tyrus cannot read the message type from a lambda
    @Override
    public void onOpen(Session openedSession, EndpointConfig config) {
        openedSession.addMessageHandler(new MessageHandler.Whole<String>() {
            @Override
            public void onMessage(String json) {
                observer.notify(parse(json));
            }
        });
    }

    void send(UserGameCommand command) throws ResponseException {
        //a closed socket means the server went away in the middle of a game
        if (!session.isOpen()) {
            throw new ResponseException(ResponseException.Reason.UNREACHABLE);
        }
        try {
            session.getBasicRemote().sendText(GSON.toJson(command));
        } catch (IOException ex) {
            throw new ResponseException(ResponseException.Reason.UNREACHABLE);
        }
    }

    void close() throws ResponseException {
        try {
            session.close();
        } catch (IOException ex) {
            throw new ResponseException(ResponseException.Reason.UNREACHABLE);
        }
    }

    //gson needs the concrete class, so the type field is read first to choose it
    private static ServerMessage parse(String json) {
        ServerMessage message = GSON.fromJson(json, ServerMessage.class);
        return switch (message.getServerMessageType()) {
            case LOAD_GAME -> GSON.fromJson(json, LoadGameMessage.class);
            case ERROR -> GSON.fromJson(json, ErrorMessage.class);
            case NOTIFICATION -> GSON.fromJson(json, NotificationMessage.class);
        };
    }
}
package server.websocket;

import com.google.gson.Gson;
import org.eclipse.jetty.websocket.api.Session;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

//remembers which game each open socket is watching, and writes to those sockets
public class ConnectionManager {
    private static final Gson GSON = new Gson();

    //concurrent because sockets close on other threads while a broadcast is running
    private final Map<Session, Integer> gameBySession = new ConcurrentHashMap<>();

    public void add(Session session, int gameID) {
        gameBySession.put(session, gameID);
    }

    public void remove(Session session) {
        gameBySession.remove(session);
    }

    public void send(Session session, ServerMessage message) {
        sendJson(session, GSON.toJson(message));
    }

    public void broadcast(int gameID, ServerMessage message) {
        broadcastExcept(gameID, null, message);
    }

    //pass the sender as excluded when they already know what they just did
    public void broadcastExcept(int gameID, Session excluded, ServerMessage message) {
        String json = GSON.toJson(message);
        gameBySession.forEach((session, watchedGameID) -> {
            if (watchedGameID == gameID && !session.equals(excluded)) {
                sendJson(session, json);
            }
        });
    }

    private void sendJson(Session session, String json) {
        if (!session.isOpen()) {
            remove(session);
            return;
        }
        try {
            session.getRemote().sendString(json);
        } catch (IOException ex) {
            //a socket that cannot be written to is gone, so stop tracking it
            remove(session);
        }
    }
}
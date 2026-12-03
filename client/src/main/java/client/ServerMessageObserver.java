package client;

import websocket.messages.ServerMessage;

//anything that wants to hear what the server pushes during a game
public interface ServerMessageObserver {
    void notify(ServerMessage message);
}

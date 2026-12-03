package service;

import chess.ChessGame;

//what a newly connected client needs, and what everyone else should be told
public record ConnectResult(ChessGame game, String notification) {
}

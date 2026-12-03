package service;

import chess.ChessGame;

//outcomeNotification is null unless the move caused check, checkmate or stalemate
public record MoveResult(ChessGame game, String moveNotification, String outcomeNotification) {
}
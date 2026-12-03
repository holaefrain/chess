package ui;

import chess.ChessBoard;
import chess.ChessGame;
import chess.ChessPiece;
import chess.ChessPosition;

import java.util.Collection;
import java.util.List;

//turns a board into coloured text; knows nothing about the server or the console
public final class BoardRenderer {
    private static final int BOARD_SIZE = 8;
    private static final String COLUMN_LETTERS = "abcdefgh";

    private static final String BORDER = EscapeSequences.SET_BG_COLOR_LIGHT_GREY
            + EscapeSequences.SET_TEXT_COLOR_BLACK;
    private static final String LIGHT_SQUARE = EscapeSequences.SET_BG_COLOR_WHITE;
    private static final String DARK_SQUARE = EscapeSequences.SET_BG_COLOR_BLACK;
    private static final String SELECTED_SQUARE = EscapeSequences.SET_BG_COLOR_YELLOW;
    private static final String LIGHT_TARGET = EscapeSequences.SET_BG_COLOR_GREEN;
    private static final String DARK_TARGET = EscapeSequences.SET_BG_COLOR_DARK_GREEN;
    private static final String WHITE_PIECE = EscapeSequences.SET_TEXT_COLOR_RED;
    private static final String BLACK_PIECE = EscapeSequences.SET_TEXT_COLOR_BLUE;
    private static final String END_OF_LINE = EscapeSequences.RESET_BG_COLOR
            + EscapeSequences.RESET_TEXT_COLOR + "\n";

    //the piece being asked about and the squares it may move to
    private record Highlight(ChessPosition selected, Collection<ChessPosition> targets) {
    }

    private static final Highlight NO_HIGHLIGHT = new Highlight(null, List.of());

    private BoardRenderer() {
    }

    public static String render(ChessBoard board, ChessGame.TeamColor perspective) {
        return render(board, perspective, NO_HIGHLIGHT);
    }

    //same board with one piece and its legal destinations picked out
    public static String render(ChessBoard board, ChessGame.TeamColor perspective,
                                ChessPosition selected, Collection<ChessPosition> targets) {
        return render(board, perspective, new Highlight(selected, targets));
    }

    //black sees the board rotated; white and observers see a1 at the bottom left
    private static String render(ChessBoard board, ChessGame.TeamColor perspective, Highlight highlight) {
        boolean whiteView = perspective != ChessGame.TeamColor.BLACK;
        StringBuilder out = new StringBuilder(EscapeSequences.SET_TEXT_BOLD);
        appendColumnLabels(out, whiteView);
        for (int i = 0; i < BOARD_SIZE; i++) {
            int row = whiteView ? BOARD_SIZE - i : i + 1;
            appendRow(out, board, row, whiteView, highlight);
        }
        appendColumnLabels(out, whiteView);
        return out.append(EscapeSequences.RESET_TEXT_BOLD_FAINT).toString();
    }

    private static void appendColumnLabels(StringBuilder out, boolean whiteView) {
        out.append(borderCell(' '));
        for (int i = 0; i < BOARD_SIZE; i++) {
            out.append(borderCell(COLUMN_LETTERS.charAt(columnAt(i, whiteView) - 1)));
        }
        out.append(borderCell(' ')).append(END_OF_LINE);
    }

    private static void appendRow(StringBuilder out, ChessBoard board, int row, boolean whiteView,
                                  Highlight highlight) {
        char label = Character.forDigit(row, 10);
        out.append(borderCell(label));
        for (int i = 0; i < BOARD_SIZE; i++) {
            ChessPosition position = new ChessPosition(row, columnAt(i, whiteView));
            out.append(square(board.getPiece(position), background(position, highlight)));
        }
        out.append(borderCell(label)).append(END_OF_LINE);
    }

    //screen position 0-7 to board column 1-8; black sees column h on the left
    private static int columnAt(int index, boolean whiteView) {
        return whiteView ? index + 1 : BOARD_SIZE - index;
    }

    //a1 is row 1 col 1 (even sum) and must be dark, so odd sums are light
    private static boolean isLightSquare(int row, int col) {
        return (row + col) % 2 != 0;
    }

    //highlights win over the normal checkerboard colours
    private static String background(ChessPosition position, Highlight highlight) {
        boolean light = isLightSquare(position.getRow(), position.getColumn());
        if (position.equals(highlight.selected())) {
            return SELECTED_SQUARE;
        }
        if (highlight.targets().contains(position)) {
            return light ? LIGHT_TARGET : DARK_TARGET;
        }
        return light ? LIGHT_SQUARE : DARK_SQUARE;
    }

    private static String borderCell(char label) {
        return BORDER + " " + label + " ";
    }

    private static String square(ChessPiece piece, String background) {
        if (piece == null) {
            return background + "   ";
        }
        String color = piece.getTeamColor() == ChessGame.TeamColor.WHITE ? WHITE_PIECE : BLACK_PIECE;
        return background + color + " " + letter(piece.getPieceType()) + " ";
    }

    private static char letter(ChessPiece.PieceType type) {
        return switch (type) {
            case KING -> 'K';
            case QUEEN -> 'Q';
            case BISHOP -> 'B';
            case KNIGHT -> 'N';
            case ROOK -> 'R';
            case PAWN -> 'P';
        };
    }
}

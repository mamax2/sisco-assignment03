package sisco.ass03.actors;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Griglia del tris
 */
public class TicTacToe {

    public static final char EMPTY = ' ';

    // le linee vincenti
    private static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}
    };

    public static char[] newBoard() {
        char[] board = new char[9];
        for (int i = 0; i < 9; i++) {
            board[i] = EMPTY;
        }
        return board;
    }

    public static char other(char mark) {
        return mark == 'X' ? 'O' : 'X';
    }

    // 'X' o 'O' se qualcuno ha fatto tris, altrimenti EMPTY
    public static char winner(char[] board) {
        for (int[] line : LINES) {
            char c = board[line[0]];
            if (c != EMPTY && c == board[line[1]] && c == board[line[2]]) {
                return c;
            }
        }
        return EMPTY;
    }

    public static boolean isFull(char[] board) {
        for (char c : board) {
            if (c == EMPTY) {
                return false;
            }
        }
        return true;
    }

    // modalità random che prende una cella libera a caso
    public static int randomMove(char[] board, Random rnd) {
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (board[i] == EMPTY) {
                free.add(i);
            }
        }
        return free.get(rnd.nextInt(free.size()));
    }

    // modalità smart in cui prova tutte le mosse e prendo quella con il punteggio minimax più alto
    public static int smartMove(char[] board, char me) {
        int bestCell = -1;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < 9; i++) {
            if (board[i] == EMPTY) {
                board[i] = me;                                // provo la mossa
                int score = minimax(board, me, other(me));
                board[i] = EMPTY;                             // nel caso la annullo
                if (score > bestScore) {
                    bestScore = score;
                    bestCell = i;
                }
            }
        }
        return bestCell;
    }

    // minimax: +1 se alla fine vinco io, -1 se vince l'avversario, 0 se è pari.
    // quando tocca a me prendo il massimo, quando tocca all'avversario il minimo
    private static int minimax(char[] board, char me, char turn) {
        char w = winner(board);
        if (w == me) {
            return 1;
        }
        if (w != EMPTY) {
            return -1;
        }
        if (isFull(board)) {
            return 0;
        }

        int best = (turn == me) ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        for (int i = 0; i < 9; i++) {
            if (board[i] == EMPTY) {
                board[i] = turn;
                int score = minimax(board, me, other(turn));
                board[i] = EMPTY;
                if (turn == me) {
                    best = Math.max(best, score);
                } else {
                    best = Math.min(best, score);
                }
            }
        }
        return best;
    }

    // funzioni di stampa

    public static String toText(char[] board) {
        String s = "";
        for (int r = 0; r < 3; r++) {
            s += "    " + show(board[r * 3]) + " " + show(board[r * 3 + 1]) + " " + show(board[r * 3 + 2]) + "\n";
        }
        return s;
    }

    private static char show(char c) {
        return c == EMPTY ? '.' : c;
    }
}

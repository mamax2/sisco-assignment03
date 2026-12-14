package pcd.ass03.actors;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class Strategy {

    //restituisce il numero della cella da giocare
    public static int choose(Board board, char symbol, boolean smart) {
        List<Integer> candidates = board.freeCells();
        if (smart) {
            List<Integer> best = new ArrayList<>(); // lista delle mosse migliori
            int bestScore = Integer.MIN_VALUE; // punteggio della mossa migliore
            for (int cell : candidates) { 
                // calcola il punteggio della mossa cell
                int score = -negamax(board.play(cell, symbol), other(symbol));
                if (score > bestScore) {
                    bestScore = score;
                    best.clear();
                }
                if (score == bestScore) best.add(cell);
            }
            candidates = best;
        }
        // sceglie una mossa a caso tra le migliori
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    //valore della mossa migliore per il giocatore che deve muovere
    private static int negamax(Board board, char toMove) {
        if (board.winner() != ' ') return -1; // ha vinto chi ha appena mosso
        if (board.isFull()) return 0;
        int best = -1;
        for (int cell : board.freeCells()) {
            best = Math.max(best, -negamax(board.play(cell, toMove), other(toMove))); // calcola il punteggio della mossa cell
        }
        return best;
    }

    //restituisce il simbolo dell'altro giocatore
    private static char other(char symbol) {
        return symbol == 'X' ? 'O' : 'X';
    }
}

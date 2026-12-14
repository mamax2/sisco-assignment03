package pcd.ass03.actors;

import java.util.ArrayList;
import java.util.List;

//Griglia immutabile
public record Board(String cells) {

    //combinazioni vincenti (righe, colonne, diagonali)
    private static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}};

    public static Board empty() {
        return new Board("         ");
    }

    //mossa
    public Board play(int cell, char symbol) {
        char[] c = cells.toCharArray();
        c[cell] = symbol;
        return new Board(new String(c));
    }

    public List<Integer> freeCells() {
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (cells.charAt(i) == ' ') free.add(i);
        }
        return free;
    }

    //controllo vincitore
    public char winner() {
        for (int[] l : LINES) {
            char a = cells.charAt(l[0]);
            if (a != ' ' && a == cells.charAt(l[1]) && a == cells.charAt(l[2])) return a;
        }
        return ' '; //nessun vincitore
    }

    //griglia piena
    public boolean isFull() {
        return cells.indexOf(' ') < 0;
    }
}

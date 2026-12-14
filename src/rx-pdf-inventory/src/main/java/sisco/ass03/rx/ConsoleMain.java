package sisco.ass03.rx;

import java.nio.file.Path;

import sisco.ass03.rx.lib.ReactiveMyLib;


public class ConsoleMain {

    public static void main(String[] args) {
        // senza argomenti scansiono la cartella di prova del progetto
        Path dir = Path.of(args.length > 0 ? args[0] : "sample-pdfs");
        ReactiveMyLib lib = new ReactiveMyLib();

        System.out.println("Scansione di " + dir.toAbsolutePath() + " ...");
        lib.getInventoryUpdates(dir)
                .skip(1)   // salto lo snapshot iniziale vuoto
                // blockingSubscribe perchè consumo sul main, così il programma non finisce prima dello stream
                .blockingSubscribe(
                        s -> System.out.printf("[%s] #%d %s (%d pagine) - pagine totali: %d%n",
                                Thread.currentThread().getName(), s.files(),
                                s.lastFound().location(), s.lastFound().pages(), s.totalPages()),
                        err -> System.err.println("Errore: " + err),
                        () -> System.out.println("Fatto."));
    }
}

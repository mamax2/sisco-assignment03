package sisco.ass03.rx;

import java.nio.file.Files;
import java.nio.file.Path;

import sisco.ass03.rx.lib.InventorySnapshot;
import sisco.ass03.rx.lib.PdfEntry;
import sisco.ass03.rx.lib.ReactiveMyLib;


public class ConsoleMain {

    public static void main(String[] args) {
        // senza argomenti scansiono la cartella di prova del progetto
        Path dir = args.length > 0 ? Path.of(args[0]) : sampleDir();
        ReactiveMyLib lib = new ReactiveMyLib();

        System.out.println("Scansione di " + dir.toAbsolutePath() + " ... (Ctrl+C per fermare)");
        lib.getInventoryUpdates(dir)
                .skip(1)   // salto lo snapshot iniziale vuoto
                // blockingSubscribe perchè consumo sul main, così il programma non finisce prima dello stream
                .blockingSubscribe(
                        ConsoleMain::print,
                        err -> System.err.println("Errore: " + err));
    }

    // - per i PDF rimossi, + per quelli aggiunti (tutti e due se il PDF è stato modificato)
    private static void print(InventorySnapshot s) {
        if (s.lastChange().removed() != null) {
            printEntry("-", s.lastChange().removed());
        }
        if (s.lastChange().added() != null) {
            printEntry("+", s.lastChange().added());
        }
        System.out.println("  PDF: " + s.files() + ", pagine totali: " + s.totalPages());
    }

    private static void printEntry(String sign, PdfEntry e) {
        System.out.printf("[%s] %s %s (%d pagine)%n", Thread.currentThread().getName(), sign, e.location(), e.pages());
    }

    // cartella di prova 
    private static Path sampleDir() {
        Path fromModule = Path.of("../pdfsample");
        return Files.isDirectory(fromModule) ? fromModule : Path.of("src/pdf-inventory/pdfsample");
    }
}

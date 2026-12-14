package sisco.ass03.vthreads;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import sisco.ass03.vthreads.lib.MyLib;
import sisco.ass03.vthreads.lib.PdfEntry;

/**
 * Esempio d'uso di MyLib.
 * Uso: Main [cartella], di default la cartella di prova sample-pdfs
 */
public class Main {

    public static void main(String[] args) {
        Path dir = args.length > 0 ? Path.of(args[0]) : sampleDir();

        log("chiedo l'inventario di " + dir);
        CompletableFuture<List<PdfEntry>> inventory = new MyLib().getPFDInventory(dir);
        log("richiesta fatta, il main può fare altro");   // arriva prima del risultato

        // con i virtual thread aspettare bloccando va bene, il codice resta sequenziale
        List<PdfEntry> result = inventory.join();
        long pages = 0;
        for (PdfEntry e : result.stream().sorted(Comparator.comparing(PdfEntry::location)).toList()) {
            log(e.location() + " (" + e.pages() + " pagine)");
            pages += e.pages();
        }
        log("PDF trovati: " + result.size() + ", pagine totali: " + pages);
    }

    // cartella di prova condivisa in src/pdf-inventory: la trovo sia lanciando dal modulo che dalla root
    private static Path sampleDir() {
        Path fromModule = Path.of("../sample-pdfs");
        return Files.isDirectory(fromModule) ? fromModule : Path.of("src/pdf-inventory/sample-pdfs");
    }

    private static void log(String msg) {
        System.out.println("[" + Thread.currentThread().getName() + "] " + msg);
    }
}

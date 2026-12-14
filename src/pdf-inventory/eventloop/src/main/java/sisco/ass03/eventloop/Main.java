package sisco.ass03.eventloop;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.VerticleBase;
import sisco.ass03.eventloop.lib.MyLib;
import sisco.ass03.eventloop.lib.PdfEntry;

/**
 * Esempio d'uso di MyLib: chiedo l'inventario dentro un verticle,
 * così tutte le callback girano sul suo event-loop.
 * Uso: Main [cartella], di default la cartella di prova sample-pdfs
 */
public class Main {

    public static void main(String[] args) {
        String dir = args.length > 0 ? args[0] : sampleDir().toString();
        Vertx vertx = Vertx.vertx();
        vertx.deployVerticle(new InventoryVerticle(dir));
    }

    // cartella di prova condivisa in src/pdf-inventory: la trovo sia lanciando dal modulo che dalla root
    private static Path sampleDir() {
        Path fromModule = Path.of("../sample-pdfs");
        return Files.isDirectory(fromModule) ? fromModule : Path.of("src/pdf-inventory/sample-pdfs");
    }
}

class InventoryVerticle extends VerticleBase {

    private final String dir;

    InventoryVerticle(String dir) {
        this.dir = dir;
    }

    @Override
    public Future<?> start() throws Exception {
        log("chiedo l'inventario di " + dir);
        new MyLib(vertx).getPFDInventory(dir)
                .onSuccess(this::print)
                .onFailure(err -> log("errore: " + err))
                .onComplete(r -> vertx.close());   // finito: chiudo Vert.x e il programma termina
        log("richiesta fatta, l'event-loop è libero");   // arriva prima del risultato
        return super.start();
    }

    private void print(List<PdfEntry> inventory) {
        long pages = 0;
        List<PdfEntry> sorted = inventory.stream().sorted(Comparator.comparing(PdfEntry::location)).toList();
        for (PdfEntry e : sorted) {
            log(e.location() + " (" + e.pages() + " pagine)");
            pages += e.pages();
        }
        log("PDF trovati: " + inventory.size() + ", pagine totali: " + pages);
    }

    private static void log(String msg) {
        System.out.println("[" + Thread.currentThread().getName() + "] " + msg);
    }
}

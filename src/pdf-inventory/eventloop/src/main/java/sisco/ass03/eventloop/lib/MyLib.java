package sisco.ass03.eventloop.lib;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.vertx.core.CompositeFuture;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.file.FileSystem;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Inventario PDF con l'event-loop di Vert.x.
 * Nessuna chiamata blocca l'event-loop: le cartelle le leggo con il file system asincrono,
 * i PDF (PDFBox è bloccante) con executeBlocking, che li manda sui worker thread.
 * Le callback tornano sempre sull'event-loop di chi ha chiamato, quindi non serve sincronizzare niente.
 */
public class MyLib {

    private final Vertx vertx;
    private final FileSystem fs;

    public MyLib(Vertx vertx) {
        this.vertx = vertx;
        this.fs = vertx.fileSystem();
    }

    // nome come nella traccia
    public Future<List<PdfEntry>> getPFDInventory(String dir) {
        return visitDirectory(dir);
    }

    // leggo il contenuto e visito ogni elemento, la cartella è finita quando sono finiti tutti
    private Future<List<PdfEntry>> visitDirectory(String dir) {
        return fs.readDir(dir)
                .compose(children -> {
                    List<Future<List<PdfEntry>>> parts = new ArrayList<>();
                    for (String child : children) {
                        parts.add(visitEntry(child));
                    }
                    return Future.all(parts).map(MyLib::merge);
                })
                .recover(err -> {
                    log("cartella saltata: " + dir + " (" + err.getMessage() + ")");
                    return Future.succeededFuture(List.of());
                });
    }

    // lprops non segue i link simbolici, così non giro in tondo
    private Future<List<PdfEntry>> visitEntry(String path) {
        return fs.lprops(path).compose(props -> {
            if (props.isDirectory()) {
                return visitDirectory(path);
            } else if (props.isRegularFile() && isPdf(path)) {
                return readPdf(path);
            } else {
                return Future.succeededFuture(List.of());
            }
        }).recover(err -> {
            // un elemento che non riesco a leggere non deve far perdere tutta la cartella
            log("saltato: " + path + " (" + err.getMessage() + ")");
            return Future.succeededFuture(List.of());
        });
    }

    // false = le letture possono andare in parallelo sui worker, non una alla volta
    private Future<List<PdfEntry>> readPdf(String path) {
        return vertx.<List<PdfEntry>>executeBlocking(() -> List.of(countPages(path)), false)
                .recover(err -> {
                    log("PDF saltato: " + path + " (" + err.getMessage() + ")");   // corrotto o protetto
                    return Future.succeededFuture(List.of());
                });
    }

    // questa gira su un worker thread, qui posso bloccare
    private static PdfEntry countPages(String path) throws IOException {
        File file = new File(path);
        log("leggo " + file.getName());
        try (PDDocument doc = Loader.loadPDF(file)) {
            return new PdfEntry(file.getName(), file.toPath().toAbsolutePath(), doc.getNumberOfPages());
        }
    }

    // unisco le liste dei figli in una sola
    private static List<PdfEntry> merge(CompositeFuture all) {
        List<PdfEntry> result = new ArrayList<>();
        for (List<PdfEntry> part : all.<List<PdfEntry>>list()) {
            result.addAll(part);
        }
        return result;
    }

    private static boolean isPdf(String path) {
        return path.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    private static void log(String msg) {
        System.out.println("[" + Thread.currentThread().getName() + "] " + msg);
    }
}

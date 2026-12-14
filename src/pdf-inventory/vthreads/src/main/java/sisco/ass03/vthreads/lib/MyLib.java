package sisco.ass03.vthreads.lib;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Inventario PDF con i Virtual Threads.
 * Qui scrivo codice bloccante normale: un virtual thread per ogni cartella e per ogni PDF,
 * tanto costano poco e quando si bloccano sull'I/O liberano il thread vero sotto.
 */
public class MyLib {

    private static final int MAX_OPEN_PDF = 8;   // PDF aperti insieme, circa i core di un pc

    // i thread non li limito, limito la risorsa: i PDF aperti nello stesso momento
    private final Semaphore openPdf = new Semaphore(MAX_OPEN_PDF);

    // nome come nella traccia: ritorna subito, il risultato arriva nel future
    public CompletableFuture<List<PdfEntry>> getPFDInventory(Path dir) {
        CompletableFuture<List<PdfEntry>> result = new CompletableFuture<>();
        Thread.ofVirtual().name("inventory").start(() -> {
            try {
                result.complete(visitDirectory(dir));
            } catch (Exception e) {
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    // un sotto-thread per ogni sottocartella e per ogni PDF, poi aspetto che finiscano tutti
    private List<PdfEntry> visitDirectory(Path dir) {
        List<Future<List<PdfEntry>>> parts = new ArrayList<>();
        // la close dell'executor aspetta tutti i thread che ha fatto partire
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
             DirectoryStream<Path> children = Files.newDirectoryStream(dir)) {
            for (Path p : children) {
                if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {   // niente link, eviterei i cicli
                    parts.add(executor.submit(() -> visitDirectory(p)));
                } else if (isPdf(p)) {
                    parts.add(executor.submit(() -> readPdf(p)));
                }
            }
        } catch (IOException e) {
            log("cartella saltata: " + dir + " (" + e.getMessage() + ")");
        }

        List<PdfEntry> result = new ArrayList<>();
        for (Future<List<PdfEntry>> part : parts) {
            result.addAll(part.resultNow());   // sono già tutti finiti
        }
        return result;
    }

    private List<PdfEntry> readPdf(Path pdf) throws InterruptedException {
        openPdf.acquire();
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            log("leggo " + pdf.getFileName());
            return List.of(new PdfEntry(pdf.getFileName().toString(), pdf.toAbsolutePath(), doc.getNumberOfPages()));
        } catch (IOException e) {
            log("PDF saltato: " + pdf + " (" + e.getMessage() + ")");   // corrotto o protetto
            return List.of();
        } finally {
            openPdf.release();
        }
    }

    private static boolean isPdf(Path p) {
        return Files.isRegularFile(p)
                && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    private static void log(String msg) {
        // i virtual thread non hanno nome: stampo il thread intero, che mostra anche il carrier sotto
        System.out.println("[" + Thread.currentThread() + "] " + msg);
    }
}

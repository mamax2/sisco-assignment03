package sisco.ass03.rx.lib;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Versione reattiva di MyLib: emette i PDF man mano che li trova.
 * Stream cold, ogni subscribe è una scansione nuova e il dispose la ferma.
 */
public final class ReactiveMyLib {

    private static final int MAX_CONCURRENT_PARSING = 8;   // PDF letti in parallelo, circa i core di un pc

    public Flowable<PdfEntry> getPDFInventoryStream(Path dir) {
        return findPdfFiles(dir)
                .subscribeOn(Schedulers.io())
                .flatMap(this::readEntry, MAX_CONCURRENT_PARSING);
    }

    // uno snapshot per ogni PDF trovato
    public Flowable<InventorySnapshot> getInventoryUpdates(Path dir) {
        return getPDFInventoryStream(dir)
                .scan(InventorySnapshot.EMPTY, InventorySnapshot::add);
    }

    // visita ricorsiva, apro una cartella solo quando a valle chiedono altri elementi
    private Flowable<Path> findPdfFiles(Path dir) {
        return listDirectory(dir)
                .concatMap(p -> {
                    if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {   
                        return findPdfFiles(p);
                    } else if (isPdf(p)) {
                        return Flowable.just(p);
                    } else {
                        return Flowable.empty();
                    }
                });
    }

    // using chiude il DirectoryStream anche su errore o dispose
    private Flowable<Path> listDirectory(Path dir) {
        return Flowable.using(
                        () -> Files.newDirectoryStream(dir),
                        Flowable::fromIterable,
                        DirectoryStream::close)
                .onErrorResumeNext(err -> Flowable.empty());   // cartella non leggibile: la salto
    }

    private static boolean isPdf(Path p) {
        return Files.isRegularFile(p)
                && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    //ogni lettura va su un thread io
    private Flowable<PdfEntry> readEntry(Path pdf) {
        return Flowable.fromCallable(() -> tryCountPages(pdf))
                .subscribeOn(Schedulers.io())
                .filter(Optional::isPresent)
                .map(Optional::get);
    }

    //dopo uno Stop arriverebbe a stream cancellato, quindi qui lo gestisco
    private static Optional<PdfEntry> tryCountPages(Path pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            return Optional.of(new PdfEntry(pdf.getFileName().toString(), pdf.toAbsolutePath(), doc.getNumberOfPages()));
        } catch (IOException e) {
            return Optional.empty();   // PDF corrotto o protetto: lo salto
        }
    }
}

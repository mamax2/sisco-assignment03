package sisco.ass03.rx.lib;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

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
    private static final int CHECK_PERIOD_SEC = 2;         // ogni quanto ricontrollo la cartella

    // ultima versione vista di un PDF, entry è null se non si riesce a leggere
    private record KnownPdf(long lastModified, long size, PdfEntry entry) {}

    // una scansione sola, lo stream finisce con la visita
    public Flowable<PdfEntry> getPDFInventoryStream(Path dir) {
        return findPdfFiles(dir)
                .subscribeOn(Schedulers.io())
                .flatMap(this::readEntry, MAX_CONCURRENT_PARSING);
    }

    // uno snapshot per ogni PDF aggiunto, modificato o rimosso. Non finisce mai, si ferma con dispose
    public Flowable<InventorySnapshot> getInventoryUpdates(Path dir) {
        return Flowable.defer(() -> {
                    Map<Path, KnownPdf> known = new ConcurrentHashMap<>();   // una mappa per ogni subscribe
                    return findChanges(dir, known)
                            .repeatWhen(end -> end.delay(CHECK_PERIOD_SEC, TimeUnit.SECONDS));
                })
                .scan(InventorySnapshot.EMPTY, InventorySnapshot::apply);
    }

    // un controllo della cartella: prima i PDF nuovi o modificati, poi quelli spariti
    private Flowable<InventoryChange> findChanges(Path dir, Map<Path, KnownPdf> known) {
        Flowable<InventoryChange> updated = findPdfFiles(dir)
                .subscribeOn(Schedulers.io())
                .filter(p -> isNewOrModified(p, known.get(p)))
                .flatMap(p -> readChange(p, known), MAX_CONCURRENT_PARSING);
        Flowable<InventoryChange> removed = Flowable.fromIterable(known.keySet())
                .subscribeOn(Schedulers.io())
                .filter(p -> !isPdf(p))
                .map(p -> new InventoryChange(known.remove(p).entry(), null));
        return updated.concatWith(removed)
                .filter(c -> c.removed() != null || c.added() != null);   // PDF illeggibile: niente da dire
    }

    private static boolean isNewOrModified(Path pdf, KnownPdf old) {
        return old == null
                || old.lastModified() != pdf.toFile().lastModified()
                || old.size() != pdf.toFile().length();
    }

    // data e dimensione le prendo prima di leggere: se il file cambia intanto, me ne accorgo al giro dopo
    private Flowable<InventoryChange> readChange(Path pdf, Map<Path, KnownPdf> known) {
        return Flowable.fromCallable(() -> {
            long lastModified = pdf.toFile().lastModified();
            long size = pdf.toFile().length();
            PdfEntry entry = tryCountPages(pdf).orElse(null);
            KnownPdf old = known.put(pdf, new KnownPdf(lastModified, size, entry));
            return new InventoryChange(old == null ? null : old.entry(), entry);
        }).subscribeOn(Schedulers.io());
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
        } catch (IOException | RuntimeException e) {
            return Optional.empty();   // PDF corrotto, protetto o ancora in copia: lo salto
        }
    }
}

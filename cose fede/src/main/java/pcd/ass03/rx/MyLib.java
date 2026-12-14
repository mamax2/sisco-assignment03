package pcd.ass03.rx;

import io.reactivex.rxjava3.core.Observable;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

public class MyLib {

    
    public Observable<PdfInfo> getPFDInventory(Path dir) {
        return Observable.create(emitter -> {
            try (Stream<Path> paths = Files.walk(dir)) {
                var it = paths
                        .filter(Files::isRegularFile)
                        .filter(p -> p.toString().toLowerCase().endsWith(".pdf"))
                        .iterator();
                while (!emitter.isDisposed() && it.hasNext()) {
                    Path p = it.next();
                    try (PDDocument doc = Loader.loadPDF(p.toFile())) {
                        emitter.onNext(new PdfInfo(
                                p.getFileName().toString(), p, doc.getNumberOfPages()));
                    } catch (IOException e) {
                        System.err.println("PDF saltato: " + p + " (" + e.getMessage() + ")");
                    }
                }
                emitter.onComplete();
            } catch (Exception e) {
                emitter.tryOnError(e);
            }
        });
    }
}
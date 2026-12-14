package pcd.ass03.rx;

import io.reactivex.rxjava3.schedulers.Schedulers;

import java.nio.file.Path;

public class Main {

    
    public static void main(String[] args) {
        Path dir = Path.of(args.length > 0 ? args[0] : ".");

        new MyLib()
                .getPFDInventory(dir)
                .subscribeOn(Schedulers.io())
                .blockingSubscribe(
                        info -> System.out.println(info.pages() + " pagine - " + info.location()),
                        error -> System.err.println("Errore: " + error),
                        () -> System.out.println("Scansione completata"));
    }
}
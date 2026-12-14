package sisco.ass03.rx.gui;

import java.nio.file.Path;

import javax.swing.SwingUtilities;

import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import sisco.ass03.rx.lib.ReactiveMyLib;

/**
 * Controller
 * Collega la libreria reattiva alla vista.
 * Start = subscribe a uno stream nuovo, Stop = dispose della subscription e cancella lo stream risalendo la catena.
 */
public class InventoryController {

    // scheduler che esegue sull'EDT (gui)
    private static final Scheduler EDT = Schedulers.from(SwingUtilities::invokeLater);

    private final ReactiveMyLib lib;
    private InventoryView view;
    private Disposable currentScan = Disposable.disposed();   // usato solo dall'EDT

    public InventoryController(ReactiveMyLib lib) {
        this.lib = lib;
    }

    public void attach(InventoryView view) {
        this.view = view;
    }

    // chiamato dall'EDT quando premo Start
    public void start(Path dir) {
        log("START: scansione di " + dir);
        currentScan.dispose();   // mai due scansioni insieme
        view.scanStarted(dir);
        currentScan = lib.getInventoryUpdates(dir)
                .observeOn(EDT)   // la scansione gira sui thread io, gli aggiornamenti arrivano sull'EDT
                .subscribe(view::showSnapshot,
                        err -> { log("errore: " + err); view.scanFailed(err); },
                        () -> { log("scansione completata"); view.scanCompleted(); });
    }

    // chiamato dall'EDT quando premo Stop o chiudo la finestra
    public void stop() {
        if (!currentScan.isDisposed()) {
            log("STOP: fermo la scansione");
            currentScan.dispose();
            view.scanStopped();
        }
        // TODO (report) alternativa: Stop come stream di click + takeUntil(stopClicks)
    }

    // il nome del thread fa vedere chi sta facendo cosa
    private static void log(String msg) {
        System.out.println("[" + Thread.currentThread().getName() + "] " + msg);
    }
}

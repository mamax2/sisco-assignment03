package pcd.ass03.rx;

import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import javax.swing.*;
import java.awt.BorderLayout;
import java.nio.file.Path;

public class Gui {

    private final MyLib lib = new MyLib();
    // Scheduler per eseguire le operazioni sul thread della GUI
    private final Scheduler swing = Schedulers.from(SwingUtilities::invokeLater);

    private final DefaultListModel<String> model = new DefaultListModel<>();// modello per la lista dei PDF trovati
    private final JButton start = new JButton("Scegli cartella");
    private final JButton stop = new JButton("Stop");
    private final JLabel status = new JLabel("Pronto");

    private Disposable scan;

    
    private void show() {
        JFrame frame = new JFrame("Inventario PDF");

        JPanel buttons = new JPanel();
        buttons.add(start);
        buttons.add(stop);
        stop.setEnabled(false);

        frame.add(buttons, BorderLayout.NORTH); // aggiunge i pulsanti in alto
        frame.add(new JScrollPane(new JList<>(model)), BorderLayout.CENTER); // aggiunge la lista dei PDF trovati al centro
        frame.add(status, BorderLayout.SOUTH); // aggiunge lo stato in basso

        //click sul pulsante start per scegliere la cartella da scansionare
        start.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
                startScan(chooser.getSelectedFile().toPath());
            }
        });
        //click sul pulsante stop per interrompere la scansion
        stop.addActionListener(e -> stopScan());

        frame.setSize(700, 450);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null); // centra la finestra sullo schermo
        frame.setVisible(true);
    }

    private void startScan(Path dir) {
        model.clear();
        setRunning(true);
        status.setText("Scansione in corso...");

        scan = lib.getPFDInventory(dir)
                .subscribeOn(Schedulers.io()) // esegue la scansione in un thread separato
                .observeOn(swing)
                .subscribe(
                        info -> {
                            model.addElement(info.pages() + " pagine - " + info.location());
                            status.setText("PDF trovati: " + model.size());
                        },
                        // gestisce eventuali errori durante la scansione
                        error -> {
                            status.setText("Errore: " + error);
                            setRunning(false);
                        },
                        //scansione completata
                        () -> {
                            status.setText("Completata. PDF trovati: " + model.size());
                            setRunning(false);
                        });
    }

    private void stopScan() {
        scan.dispose();
        status.setText("Interrotta. PDF trovati: " + model.size());
        setRunning(false);
    }

    //abilita/disabilita i pulsanti start e stop in base allo stato della scansione
    private void setRunning(boolean running) {
        start.setEnabled(!running);
        stop.setEnabled(running);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Gui().show());
    }
}
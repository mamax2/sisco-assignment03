package sisco.ass03.rx.gui;

import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;

import sisco.ass03.rx.lib.InventoryChange;
import sisco.ass03.rx.lib.InventorySnapshot;
import sisco.ass03.rx.lib.PdfEntry;

/**
 * Vista passiva
 * mostra i dati e passa i click al controller.
 */
public class InventoryView extends JFrame {

    private final JTextField dirField = new JTextField(defaultDirectory(), 35);
    private final JButton browseButton = new JButton("...");
    private final JButton startButton = new JButton("Start");
    private final JButton stopButton = new JButton("Stop");
    private final JLabel statusLabel = new JLabel("Idle");
    private final DefaultTableModel tableModel =
            new DefaultTableModel(new Object[] {"Name", "Location", "Pages"}, 0) {
                @Override public boolean isCellEditable(int row, int col) { return false; }
            };

    public InventoryView(Consumer<Path> onStart, Runnable onStop) {
        super("PDF Inventory - RxJava");

        JPanel top = new JPanel();
        top.add(new JLabel("Directory:"));
        top.add(dirField);
        top.add(browseButton);
        top.add(startButton);
        top.add(stopButton);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(new JTable(tableModel)), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);

        browseButton.addActionListener(e -> chooseDirectory());
        startButton.addActionListener(e -> onStart.accept(Path.of(dirField.getText().trim())));
        stopButton.addActionListener(e -> onStop.run());
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                onStop.run();   // chiudendo la finestra fermo anche la scansione
                System.exit(0);
            }
        });

        setRunning(false);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(900, 500);
        setLocationRelativeTo(null);
    }


    public void scanStarted(Path dir) {
        tableModel.setRowCount(0);
        statusLabel.setText("Scanning " + dir + " ...");
        setRunning(true);
    }

    public void showSnapshot(InventorySnapshot s) {
        InventoryChange c = s.lastChange();
        if (c != null) {   // il primo snapshot è quello vuoto
            if (c.removed() != null) {
                removeRow(c.removed());
            }
            if (c.added() != null) {
                PdfEntry e = c.added();
                tableModel.addRow(new Object[] {e.name(), e.location().getParent(), e.pages()});
            }
        }
        statusLabel.setText("Watching... " + s.files() + " PDF files, " + s.totalPages() + " pages");
    }

    public void scanStopped() {
        statusLabel.setText("Stopped by the user - " + statusSummary());
        setRunning(false);
    }

    public void scanFailed(Throwable err) {
        statusLabel.setText("Error: " + err.getMessage());
        setRunning(false);
    }

    // helper

    private void removeRow(PdfEntry e) {
        for (int i = 0; i < tableModel.getRowCount(); i++) {
            if (tableModel.getValueAt(i, 0).equals(e.name())
                    && tableModel.getValueAt(i, 1).equals(e.location().getParent())) {
                tableModel.removeRow(i);
                return;
            }
        }
    }

    private String statusSummary() {
        return tableModel.getRowCount() + " PDF files found";
    }

    // durante la scansione si può  premere solo Stop
    private void setRunning(boolean running) {
        startButton.setEnabled(!running);
        browseButton.setEnabled(!running);
        dirField.setEnabled(!running);
        stopButton.setEnabled(running);
    }

    private static String defaultDirectory() {
        for (String candidate : new String[] {"../pdfsample", "src/pdf-inventory/pdfsample"}) {
            Path dir = Path.of(candidate);
            if (Files.isDirectory(dir)) {
                return dir.toAbsolutePath().normalize().toString();
            }
        }
        return System.getProperty("user.home");
    }

    private void chooseDirectory() {
        JFileChooser chooser = new JFileChooser(dirField.getText());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            dirField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }
}

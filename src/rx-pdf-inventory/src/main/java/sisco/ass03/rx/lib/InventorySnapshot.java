package sisco.ass03.rx.lib;

/**
 * Stato dell'inventario in un certo momento della scansione.
 * ogni PDF trovato produce uno snapshot nuovo (operatore scan),
 * così chi lo riceve (la GUI) non vede cambiare i dati mentre li sta leggendo.
 */
public record InventorySnapshot(int files, long totalPages, PdfEntry lastFound) {

    // stato iniziale, lastFound è null perché non ho ancora trovato niente
    public static final InventorySnapshot EMPTY = new InventorySnapshot(0, 0, null);

    //vecchio snapshot + nuovo PDF = nuovo snapshot
    public InventorySnapshot add(PdfEntry entry) {
        return new InventorySnapshot(files + 1, totalPages + entry.pages(), entry);
    }
}

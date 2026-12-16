package sisco.ass03.rx.lib;

/**
 * Stato dell'inventario in un certo momento.
 * ogni modifica produce uno snapshot nuovo (operatore scan),
 * così chi lo riceve (la GUI) non vede cambiare i dati mentre li sta leggendo.
 */
public record InventorySnapshot(int files, long totalPages, InventoryChange lastChange) {

    // stato iniziale, lastChange è null perché non ho ancora trovato niente
    public static final InventorySnapshot EMPTY = new InventorySnapshot(0, 0, null);

    //vecchio snapshot + modifica = nuovo snapshot
    public InventorySnapshot apply(InventoryChange change) {
        int newFiles = files;
        long newPages = totalPages;
        if (change.removed() != null) {
            newFiles--;
            newPages -= change.removed().pages();
        }
        if (change.added() != null) {
            newFiles++;
            newPages += change.added().pages();
        }
        return new InventorySnapshot(newFiles, newPages, change);
    }
}

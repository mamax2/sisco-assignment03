package sisco.ass03.rx.lib;

/**
 * Una modifica dell'inventario.
 * PDF aggiunto: removed è null. PDF rimosso: added è null.
 * PDF modificato: ci sono tutti e due, la versione vecchia e quella nuova.
 */
public record InventoryChange(PdfEntry removed, PdfEntry added) {
}

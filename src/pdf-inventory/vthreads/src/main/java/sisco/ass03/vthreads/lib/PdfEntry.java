package sisco.ass03.vthreads.lib;

import java.nio.file.Path;

/**
 * Elemento dell'inventario: nome, posizione e numero di pagine di un PDF.
 */
public record PdfEntry(String name, Path location, int pages) {
}

package sisco.ass03.eventloop.lib;

import java.nio.file.Path;

/**
 * Un elemento dell'inventario: nome, posizione e numero di pagine di un PDF.
 * È un record immutabile, quindi passa da un thread all'altro senza problemi.
 */
public record PdfEntry(String name, Path location, int pages) {
}

package com.library.model.dto;

/**
 * Numero di libri che hanno lo stesso valore, per esempio lo stesso autore.
 *
 * @param nome   valore in comune
 * @param totale numero di libri
 * @author Viozenium
 * @version 1.0.0
 */
public record ConteggioDto(String nome, long totale) {
}

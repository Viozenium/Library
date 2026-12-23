package com.library.model.repo;

/**
 * Totali calcolati dal database su tutti i libri. Senza libri i prezzi sono null.
 *
 * @author Viozenium
 * @version 1.0.0
 */
public interface BookSummary {

	long getTotale();

	long getAssegnati();

	long getUtentiConLibri();

	Double getPrezzoMedio();

	Double getPrezzoMinimo();

	Double getPrezzoMassimo();

	Double getValoreTotale();

}

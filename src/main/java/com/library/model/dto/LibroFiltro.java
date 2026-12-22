package com.library.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Filtri della ricerca avanzata dei libri.
 * I campi non valorizzati non filtrano nulla; quelli valorizzati devono valere tutti.
 *
 * @author Viozenium
 * @version 1.0.0
 */
@NoArgsConstructor
@Setter
@Getter
public class LibroFiltro {
	/** testo contenuto in titolo, autore, tipologia o ISBN */
	private String text;
	/** testo contenuto nel titolo */
	private String title;
	/** testo contenuto nella tipologia */
	private String type;
	/** testo contenuto nell'autore */
	private String author;
	/** testo contenuto nella lingua */
	private String language;
	/** prezzo minimo, incluso */
	private Double minPrice;
	/** prezzo massimo, incluso */
	private Double maxPrice;
	/** true: solo libri disponibili; false: solo libri assegnati */
	private Boolean available;
}

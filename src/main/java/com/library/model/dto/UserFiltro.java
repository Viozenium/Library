package com.library.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Filtri della ricerca degli utenti.
 * I campi non valorizzati non filtrano nulla; quelli valorizzati devono valere tutti.
 *
 * @author Viozenium
 * @version 1.0.0
 */
@NoArgsConstructor
@Setter
@Getter
public class UserFiltro {
	/** testo contenuto in nome e cognome o nell'email */
	private String text;
	/** testo contenuto nel nome */
	private String nome;
	/** testo contenuto nel cognome */
	private String cognome;
	/** testo contenuto nell'email */
	private String email;
}

package com.library.model.dto;

import java.util.List;

/**
 * Statistiche di tutto il sistema.
 *
 * @param libri  statistiche dei libri
 * @param utenti statistiche degli utenti
 * @author Viozenium
 * @version 1.0.0
 */
public record StatisticheDto(Libri libri, Utenti utenti) {

	/**
	 * Statistiche dei libri. Senza libri i prezzi valgono 0 e gli elenchi sono vuoti.
	 *
	 * @param totale       numero di libri
	 * @param assegnati    libri in possesso di un utente
	 * @param disponibili  libri senza proprietario
	 * @param prezzoMedio  prezzo medio, arrotondato al centesimo
	 * @param prezzoMinimo prezzo più basso
	 * @param prezzoMassimo prezzo più alto
	 * @param valoreTotale somma dei prezzi, arrotondata al centesimo
	 * @param perAutore    i 10 autori con più libri
	 * @param perTipologia le 10 tipologie con più libri
	 * @param perLingua    le 10 lingue con più libri
	 */
	public record Libri(long totale, long assegnati, long disponibili, double prezzoMedio, double prezzoMinimo,
			double prezzoMassimo, double valoreTotale, List<ConteggioDto> perAutore, List<ConteggioDto> perTipologia,
			List<ConteggioDto> perLingua) {
	}

	/**
	 * Statistiche degli utenti.
	 *
	 * @param totale     numero di utenti registrati
	 * @param conLibri   utenti con almeno un libro
	 * @param senzaLibri utenti senza libri
	 */
	public record Utenti(long totale, long conLibri, long senzaLibri) {
	}
}

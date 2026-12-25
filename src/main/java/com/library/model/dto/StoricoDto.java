package com.library.model.dto;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.library.model.entity.AzioneUtente;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Una voce dello storico di un utente. I campi che non riguardano l'azione sono omessi. */
@Getter
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class StoricoDto {

	private OffsetDateTime data;
	private AzioneUtente azione;
	private String descrizione;
	private String libro;
	private String isbn;
	private String altroUtente;
	private String vecchioValore;
	private String nuovoValore;

}

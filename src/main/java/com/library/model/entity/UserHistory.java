package com.library.model.entity;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Una voce dello storico di un utente. Le voci si aggiungono soltanto: non si modificano. */
@Entity
@Table(name = "user_history", indexes = { @Index(name = "ix_user_history_utente", columnList = "utente_id"),
		@Index(name = "ix_user_history_altro_utente", columnList = "altro_utente_id") })
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Getter
public class UserHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// lo storico si elimina insieme all'utente
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "utente_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User utente;

	@Convert(converter = AzioneUtenteConverter.class)
	@Column(nullable = false, length = 30)
	private AzioneUtente azione;

	@Column(nullable = false)
	private Instant data;

	// titolo e ISBN sono copiati: il libro può cambiare o essere eliminato
	private String libro;
	private String isbn;

	// chi ha dato o ricevuto il libro; resta vuoto se quell'utente viene eliminato
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "altro_utente_id")
	@OnDelete(action = OnDeleteAction.SET_NULL)
	private User altroUtente;

	private String vecchioValore;
	private String nuovoValore;

}

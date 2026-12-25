package com.library.model.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.library.model.dto.StoricoDto;
import com.library.model.entity.AzioneUtente;
import com.library.model.entity.User;
import com.library.model.entity.UserHistory;
import com.library.model.repo.UserHistoryRepository;

import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

/**
 * Storico delle modifiche degli utenti. Ogni voce viene salvata insieme alla modifica
 * che descrive: se l'operazione fallisce, non resta nemmeno la voce.
 *
 * @author Viozenium
 * @version 1.0.0
 */
@Slf4j
@Service
public class HistoryServ implements HistoryServImpl {

	@Autowired
	private UserHistoryRepository historyRep;

	/**
	 * Registra un'azione senza altri dettagli, es. la registrazione dell'utente.
	 *
	 * @param user   l'utente a cui si riferisce
	 * @param action l'azione da registrare
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	public void registerEvent(User user, AzioneUtente action) {

		save(UserHistory.builder().utente(user).azione(action));
	}

	/**
	 * Registra la modifica di un dato dell'utente.
	 *
	 * @param user     l'utente modificato
	 * @param action   il dato modificato
	 * @param oldValue valore precedente
	 * @param newValue valore nuovo
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	public void registerChange(User user, AzioneUtente action, String oldValue, String newValue) {

		save(UserHistory.builder().utente(user).azione(action).vecchioValore(oldValue).nuovoValore(newValue));
	}

	/**
	 * Registra un movimento di un libro.
	 *
	 * @param user   l'utente a cui si riferisce
	 * @param action il movimento da registrare
	 * @param title  il titolo del libro
	 * @param isbn   l'ISBN del libro
	 * @param other  chi ha dato o ricevuto il libro (null se non c'è)
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	public void registerBook(User user, AzioneUtente action, String title, String isbn, User other) {

		save(UserHistory.builder().utente(user).azione(action).libro(title).isbn(isbn).altroUtente(other));
	}

	/**
	 * Restituisce una pagina dello storico di un utente, dalla voce più recente.
	 *
	 * @param user l'utente di cui leggere lo storico
	 * @param page numero della pagina, a partire da 0
	 * @param size numero di voci per pagina
	 * @return pagina di voci in formato DTO, vuota se non ce ne sono
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	public Page<StoricoDto> findHistory(User user, int page, int size) {

		return historyRep.findByUtenteOrderByIdDesc(user, PageRequest.of(page, size)).map(this::storicoDto);
	}

	/**
	 * Salva una voce con la data attuale.
	 *
	 * @param entry voce da completare e salvare
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private void save(UserHistory.UserHistoryBuilder entry) {

		UserHistory saved = historyRep.save(entry.data(Instant.now()).build());
		log.info("Storico: " + saved.getAzione() + " per " + saved.getUtente().getEmail());
	}

	/**
	 * Converte una voce dello storico in un DTO, con data e ora del fuso orario del server.
	 *
	 * @param h voce da convertire
	 * @return DTO della voce
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private StoricoDto storicoDto(UserHistory h) {

		return new StoricoDto(
				h.getData().atZone(ZoneId.systemDefault()).toOffsetDateTime().truncatedTo(ChronoUnit.SECONDS),
				h.getAzione(), describe(h), h.getLibro(), h.getIsbn(),
				h.getAltroUtente() == null ? null : h.getAltroUtente().getEmail(),
				h.getVecchioValore(), h.getNuovoValore());
	}

	/**
	 * Descrive una voce dello storico con una frase.
	 *
	 * @param h voce da descrivere
	 * @return descrizione leggibile
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private String describe(UserHistory h) {
		String book = "«" + h.getLibro() + "»";
		String other = h.getAltroUtente() == null ? "un utente eliminato" : h.getAltroUtente().getEmail();
		String change = " da «" + h.getVecchioValore() + "» a «" + h.getNuovoValore() + "»";

		return switch (h.getAzione()) {
			case REGISTRAZIONE -> "Utente registrato";
			case NOME_MODIFICATO -> "Nome modificato" + change;
			case COGNOME_MODIFICATO -> "Cognome modificato" + change;
			case EMAIL_MODIFICATA -> "Email modificata" + change;
			case LIBRO_PRESO -> "Ha preso " + book;
			case LIBRO_CEDUTO -> "Ha passato " + book + " a " + other;
			case LIBRO_RICEVUTO -> "Ha ricevuto " + book + " da " + other;
			case LIBRO_RESTITUITO -> "Ha restituito " + book;
			case LIBRO_ELIMINATO -> "Non ha più " + book + ": il libro è stato eliminato";
			case RESET -> "Reset: restituiti tutti i libri";
		};
	}

}

package com.library.controller;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.exc.StreamReadException;

import com.library.model.exception.AuthorException;
import com.library.model.exception.BookAlreadyAssignedException;
import com.library.model.exception.BookAlreadyExistsException;
import com.library.model.exception.BookListException;
import com.library.model.exception.BookNotFoundException;
import com.library.model.exception.BookNotInPossessionException;
import com.library.model.exception.InvalidPriceException;
import com.library.model.exception.IsbnException;
import com.library.model.exception.LanguageException;
import com.library.model.exception.MaxBooksException;
import com.library.model.exception.SortException;
import com.library.model.exception.TitleException;
import com.library.model.exception.TypeException;
import com.library.model.exception.UserAlreadyExistException;
import com.library.model.exception.UserDataException;
import com.library.model.exception.UserNotFoundException;

/**
 * Converte le eccezioni in risposte HTTP con il codice di stato corretto.
 * Le eccezioni di Spring (parametri mancanti, JSON non valido, campi vuoti...)
 * sono gestite da {@link ResponseEntityExceptionHandler}.
 *
 * @author Viozenium
 * @version 1.0.0
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	/**
	 * Elemento inesistente: 404.
	 *
	 * @param e eccezione sollevata
	 * @return dettaglio dell'errore
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@ExceptionHandler({ BookNotFoundException.class, UserNotFoundException.class })
	public ProblemDetail notFound(RuntimeException e) {

		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
	}

	/**
	 * Richiesta in conflitto con i dati presenti: 409.
	 *
	 * @param e eccezione sollevata
	 * @return dettaglio dell'errore
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@ExceptionHandler({ BookAlreadyExistsException.class, BookAlreadyAssignedException.class,
			BookNotInPossessionException.class, MaxBooksException.class, UserAlreadyExistException.class })
	public ProblemDetail conflict(RuntimeException e) {

		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
	}

	/**
	 * Vincolo del database violato (es. due richieste contemporanee): 409.
	 * Il messaggio originale contiene dettagli SQL, quindi non viene esposto.
	 *
	 * @param e eccezione sollevata
	 * @return dettaglio dell'errore
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ProblemDetail dataConflict(DataIntegrityViolationException e) {

		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Dati in conflitto con quelli già presenti");
	}

	/**
	 * Un'altra richiesta sta cambiando o ha appena eliminato gli stessi dati: 409.
	 *
	 * @param e eccezione sollevata
	 * @return dettaglio dell'errore
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@ExceptionHandler(ConcurrencyFailureException.class)
	public ProblemDetail concurrentRequest(ConcurrencyFailureException e) {

		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"Un'altra richiesta sta modificando gli stessi dati, riprova");
	}

	/**
	 * Dati inseriti non validi: 400.
	 *
	 * @param e eccezione sollevata
	 * @return dettaglio dell'errore
	 * @author Viozenium
	 * @version 1.0.3
	 */
	@ExceptionHandler({ InvalidPriceException.class, TitleException.class, TypeException.class,
			AuthorException.class, LanguageException.class, IsbnException.class, SortException.class,
			BookListException.class, UserDataException.class })
	public ProblemDetail badRequest(RuntimeException e) {

		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
	}

	/**
	 * JSON illeggibile o con valori del tipo sbagliato: 400, con il punto da correggere.
	 *
	 * @param e       eccezione sollevata
	 * @param headers intestazioni della risposta
	 * @param status  codice di stato
	 * @param request richiesta ricevuta
	 * @return dettaglio dell'errore
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {

		return handleExceptionInternal(e, ProblemDetail.forStatusAndDetail(status, describeJsonError(e)), headers,
				status, request);
	}

	/**
	 * Spiega perché il JSON non si può leggere e in quale punto.
	 *
	 * @param e eccezione sollevata
	 * @return messaggio per chi ha inviato la richiesta
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private String describeJsonError(HttpMessageNotReadableException e) {
		JsonProcessingException error = null;
		// l'errore di sintassi, se c'è, è più preciso di quelli che lo contengono
		for (Throwable t = e; t != null && !(error instanceof StreamReadException); t = t.getCause()) {
			if (t instanceof JsonProcessingException json) {
				error = json;
			}
		}
		if (error == null) {
			return "Il corpo della richiesta manca o non si può leggere";
		}

		JsonLocation location = error.getLocation();
		String where = location == null ? ""
				: " alla riga " + location.getLineNr() + ", colonna " + location.getColumnNr();
		if (!(error instanceof StreamReadException)) {
			return "Valore non adatto" + where + ": controlla che testi, numeri ed elenchi siano dove previsto";
		}
		if (error.getOriginalMessage().contains("UTF-8")) {
			return "Testo non leggibile" + where + ": il JSON deve essere salvato e inviato in UTF-8";
		}
		return "JSON non valido" + where + ": controlla virgole, virgolette e barre rovesciate (\\) "
				+ "vicino a quel punto. L'apostrofo si scrive così com'è, senza barra davanti";
	}

}

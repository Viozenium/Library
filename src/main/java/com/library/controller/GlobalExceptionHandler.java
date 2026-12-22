package com.library.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.library.model.exception.AuthorException;
import com.library.model.exception.BookAlreadyAssignedException;
import com.library.model.exception.BookAlreadyExistsException;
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
	 * Dati inseriti non validi: 400.
	 *
	 * @param e eccezione sollevata
	 * @return dettaglio dell'errore
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@ExceptionHandler({ InvalidPriceException.class, TitleException.class, TypeException.class,
			AuthorException.class, LanguageException.class, IsbnException.class, SortException.class })
	public ProblemDetail badRequest(RuntimeException e) {

		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
	}

}

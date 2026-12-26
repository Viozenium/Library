package com.library.model.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.library.model.dto.LibroDtoIn;
import com.library.model.dto.LibroDtoOut;
import com.library.model.dto.LibroFiltro;
import com.library.model.entity.AzioneUtente;
import com.library.model.entity.Book;
import com.library.model.entity.User;
import com.library.model.exception.AuthorException;
import com.library.model.exception.BookAlreadyAssignedException;
import com.library.model.exception.BookAlreadyExistsException;
import com.library.model.exception.BookListException;
import com.library.model.exception.BookNotFoundException;
import com.library.model.exception.BookNotInPossessionException;
import com.library.model.exception.InvalidPriceException;
import com.library.model.exception.IsbnException;
import com.library.model.exception.LanguageException;
import com.library.model.exception.SortException;
import com.library.model.exception.TitleException;
import com.library.model.exception.TypeException;
import com.library.model.repo.BookRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Predicate;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@EnableCaching
@Service
public class BookServ implements BookServImpl{

	/** Campi su cui si possono ordinare i risultati della ricerca. */
	private static final Set<String> SORT_FIELDS = Set.of("titolo", "autore", "tipologia", "linguaggio", "costo");

	@Autowired
	private BookRepository bookRep;
	@Autowired
	private HistoryServ history;
	@PersistenceContext
	private EntityManager em;

// ----------------------------------------------------- BOOK -------------------------------------------------------------

	/**
	 * Crea un nuovo libro e lo salva nel sistema, se non esiste già.
	 * <p>
	 * Il libro viene creato solo se non esiste già un libro con lo stesso ISBN o con gli stessi dati.
	 * Prezzo e informazioni devono essere già stati validati.
	 * In caso contrario, viene sollevata un'eccezione.
	 * </p>
	 *
	 * @param title     il titolo del libro
	 * @param type      la tipologia (genere) del libro
	 * @param author    l'autore del libro
	 * @param language  la lingua in cui è scritto il libro
	 * @param isbnId    l'identificativo ISBN del libro
	 * @param price     il prezzo del libro (deve essere maggiore di 0)
	 * @throws BookAlreadyExistsException se il libro è già presente nel sistema
	 * @author Viozenium
	 * @version 1.0.3
	 */
	@Transactional
	private void createBook(String title, String type, String author, String language, String isbnId, double price) {

		Book book = Book.builder().titolo(title).tipologia(type).autore(author).linguaggio(language).costo(price).identificativoIsbn(isbnId).build();

		if (finderType1(isbnId) != null
				|| bookRep.existsByTitoloAndTipologiaAndAutoreAndLinguaggio(title, type, author, language)) {
			
			log.error("il codice: " + isbnId + " risulta già presente nel sistema");
			throw new BookAlreadyExistsException(Messages.get("libro.esistente", isbnId));
		} else {
			log.info("il libro è stato correttamente creato: " + book.toString());
			bookRep.save(book);
		}

	}


	/**
	 * Cerca un libro nel repository tramite identificativo ISBN.
	 *
	 * @param isbnId identificativo ISBN del libro
	 * @return il libro trovato, oppure {@code null} se non esiste
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private Book finderType1(String isbnId) {

		Book b = null;
		b = bookRep.findByIdentificativoIsbn(isbnId);
		log.info("libro trovato con codice: " + isbnId);
		return b;
	}

	/**
	 * Cerca un libro nel repository tramite titolo e identificativo ISBN.
	 *
	 * @param title  titolo del libro
	 * @param isbnId identificativo ISBN del libro
	 * @return il libro trovato
	 * @throws BookNotFoundException se il libro non viene trovato
	 * @author Viozenium
	 * @version 1.0.2
	 */
	private Book finderType2(String title, String isbnId) {

		Book b = null;

		b = bookRep.findByTitoloAndIdentificativoIsbn(title, isbnId);
		if (b == null) {
			log.error("Il libro " + title + " non è stato trovato con codice: " + isbnId);
			throw new BookNotFoundException(Messages.get("libro.nonTrovato"));
		}
		
		log.info(title + " con codice: " + isbnId + " è stato trovato");
		return b;
	}
	
	/**
	 * Blocca un libro fino alla fine dell'operazione e ne rilegge i dati.
	 * Una richiesta contemporanea sullo stesso libro aspetta il suo turno
	 * e trova il proprietario aggiornato.
	 *
	 * @param book il libro da bloccare
	 * @return il libro con i dati aggiornati
	 * @throws BookNotFoundException se nel frattempo il libro è stato eliminato
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private Book lock(Book book) {

		Book b = bookRep.findWithLockById(book.getId());
		if (b == null) {
			log.error("Il libro con codice: " + book.getIdentificativoIsbn() + " è stato eliminato");
			throw new BookNotFoundException(Messages.get("libro.nonTrovato"));
		}
		// il blocco da solo non aggiorna un libro già letto in questa operazione
		em.refresh(b);
		return b;
	}

	/**
	 * Verifica che un libro appartenga all'utente indicato.
	 *
	 * @param book il libro da controllare
	 * @param user l'utente che dovrebbe possederlo
	 * @throws BookNotInPossessionException se il libro è disponibile o di un altro utente
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private void checkOwner(Book book, User user) {

		if (book.getProprietario() == null || !book.getProprietario().getId().equals(user.getId())) {
			log.error("Il libro " + book.getIdentificativoIsbn() + " non è in possesso di " + user.getEmail());
			throw new BookNotInPossessionException(
					Messages.get("libro.nonPosseduto", book.getTitolo(), user.getEmail()));
		}
	}

	/**
	 * Assegna un utente come proprietario di un libro identificato da titolo e ISBN.
	 * Il libro viene aggiornato e salvato nel repository.
	 * Un libro già assegnato deve essere prima restituito.
	 *
	 * @param user   l'utente da assegnare come proprietario
	 * @param title  il titolo del libro
	 * @param isbnId l'ISBN del libro
	 * @return l'oggetto {@link Book} aggiornato con il nuovo proprietario
	 * @throws BookAlreadyAssignedException se il libro ha già un proprietario
	 * @author Viozenium
	 * @version 1.0.3
	 */
	@Transactional
	private Book setUser(User user, String title, String isbnId) {
		Book b = lock(finderType2(title, isbnId));
		if (b.getProprietario() != null) {
			log.error("Il libro " + title + " con codice: " + isbnId + " è già assegnato");
			throw new BookAlreadyAssignedException(Messages.get("libro.assegnato"));
		}
		b.setProprietario(user);
		log.info(title + " correttamente aggiunto: " + b.getProprietario());
		bookRep.save(b);
		return b;
	}
	
	/**
	 * Rimuove il proprietario da un libro identificato da titolo e ISBN.
	 * Il libro viene aggiornato e salvato nel repository.
	 *
	 * @param user   l'utente che restituisce il libro
	 * @param title  il titolo del libro
	 * @param isbnId l'ISBN del libro
	 * @return l'oggetto {@link Book} aggiornato senza proprietario
	 * @throws BookNotInPossessionException se il libro non è più dell'utente
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Transactional
	private Book removeBook(User user, String title, String isbnId) {
		Book b = lock(finderType2(title, isbnId));
		checkOwner(b, user);
		b.setProprietario(null);
		log.info(title + " correttamente rimosso");
		bookRep.save(b);
		return b;
	}

	/**
	 * Genera un identificativo ISBN personalizzato in base ai dati del libro.
	 * Alle iniziali segue un codice calcolato su tutti i campi: libri diversi hanno
	 * codici diversi, mentre lo stesso libro genera sempre lo stesso codice.
	 * Le iniziali contengono solo lettere e cifre: simboli come / non sono ammessi negli indirizzi.
	 *
	 * @param title    titolo del libro
	 * @param type     tipologia del libro
	 * @param author   autore del libro
	 * @param language lingua del libro
	 * @return una stringa ISBN generata
	 * @author Viozenium
	 * @version 1.0.2
	 */
	private String createIsbn(String title, String type, String author, String language) {

		String isbn = "";
		isbn += initials(title, 2);
		isbn += "-";
		isbn += initials(type, 1);
		isbn += initials(author, 1);
		isbn += initials(language, 1);
		isbn += "-";

		String dati = String.join("\n", title, type, author, language);
		isbn += UUID.nameUUIDFromBytes(dati.getBytes(StandardCharsets.UTF_8)).toString().substring(0, 8).toUpperCase();

		log.info("Codice isbn creato: " + isbn);
		return isbn;
	}

	/**
	 * Restituisce le prime lettere o cifre di un testo, saltando spazi e simboli.
	 *
	 * @param text testo di partenza
	 * @param max  numero massimo di caratteri
	 * @return iniziali del testo, X se non contiene né lettere né cifre
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private String initials(String text, int max) {
		String initials = text.codePoints().filter(Character::isLetterOrDigit).limit(max)
				.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();

		return initials.isEmpty() ? "X" : initials;
	}

	/**
	 * Toglie gli spazi all'inizio e alla fine di un testo.
	 *
	 * @param text testo da pulire (può essere null)
	 * @return testo senza spazi ai bordi, null se assente
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private String clean(String text) {

		return text == null ? null : text.strip();
	}
	
	/**
	 * Elimina un libro dal sistema in base all'identificativo ISBN.
	 *
	 * @param isbn identificativo ISBN del libro da eliminare
	 * @throws BookNotFoundException se il libro non è presente nel sistema
	 * @author Viozenium
	 * @version 1.0.3
	 */
	@Override
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	public void deleteBook(String isbn) {

		delete(findExisting(isbn));
		log.info("Libro con codice: " + isbn + " Rimosso");

	}

	/**
	 * Elimina un libro. Se qualcuno lo possiede, lo segnala nel suo storico.
	 *
	 * @param book il libro da eliminare
	 * @throws BookNotFoundException se nel frattempo il libro è già stato eliminato
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private void delete(Book book) {

		Book b = lock(book);
		if (b.getProprietario() != null) {
			history.registerBook(b.getProprietario(), AzioneUtente.LIBRO_ELIMINATO, b.getTitolo(),
					b.getIdentificativoIsbn(), null);
		}
		bookRep.delete(b);
	}

	/**
	 * Crea una lista di libri a partire dai dati contenuti in each elemento della lista fornita.
	 * Per ogni libro richiama createDtoInParam per generare il relativo DTO e registrarlo nel sistema.
	 * Se un libro non è valido non ne viene salvato nessuno e l'errore indica quale correggere.
	 *
	 * @param newBooks lista dei libri da creare
	 * @throws BookListException se un libro contiene dati non validi
	 * @throws BookAlreadyExistsException se il libro è già presente
	 * @author Viozenium
	 * @version 1.0.4
	 */
	@Override
	@Transactional
	public void createListBookJson(List<LibroDtoIn> newBooks) {
		
		int position = 0;
		for (LibroDtoIn newBook : newBooks) {
			position++;
			if (newBook == null) {
				throw new BookListException(Messages.get("libro.lista.vuoto", position));
			}
			try {
				createDtoInParam(
						newBook.getTitolo(), newBook.getTipologia(),
						newBook.getAutore(), newBook.getLinguaggio(),
						Optional.ofNullable(newBook.getCosto()).orElse(0.0)
						);
			} catch (BookAlreadyExistsException e) {
				throw new BookAlreadyExistsException(
						Messages.get("libro.lista.errore", position, newBook.getTitolo(), e.getMessage()), e);
			} catch (InvalidPriceException | TitleException | TypeException | AuthorException
					| LanguageException e) {
				throw new BookListException(
						Messages.get("libro.lista.errore", position, newBook.getTitolo(), e.getMessage()), e);
			}
		}
	    
	}

	/**
	 * Elimina più libri in una sola operazione. Un ISBN ripetuto conta una volta sola.
	 * Se un libro non esiste non ne viene eliminato nessuno e l'errore indica quale.
	 *
	 * @param isbnList identificativi ISBN dei libri da eliminare
	 * @return numero di libri eliminati
	 * @throws BookNotFoundException se un libro non è presente nel sistema
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Override
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	public int deleteBooks(List<String> isbnList) {

		Set<String> unique = new LinkedHashSet<>(isbnList);
		for (String isbn : unique) {
			Book b = isbn == null ? null : finderType1(isbn);
			if (b == null) {
				log.error("Libro non presente: " + isbn);
				throw new BookNotFoundException(Messages.get("libro.nonPresenteIsbn", isbn));
			}
			delete(b);
		}
		log.info("Libri rimossi: " + unique);
		return unique.size();
	}

	/**
	 * Valida il prezzo del libro.
	 *
	 * @param p prezzo da validare
	 * @throws InvalidPriceException se il prezzo è minore o uguale a zero
	 * @author Viozenium
	 * @version 1.0.2
	 */
	private void validatePrice(double p) {

		boolean valid = p > 0;
		if (!valid) {
			log.error("Il prezzo inserito non è valido: " + p);
			throw new InvalidPriceException(Messages.get("libro.prezzo"));
		}
		
	}
	
	/**
	 * Valida le informazioni di un libro
	 * 	<li>title: non deve essere vuoto (esistono titoli brevi, come "It")</li>
	 *  <li>type: deve avere almeno 4 caratteri e non essere vuoto</li>
	 *  <li>author: deve avere almeno 4 caratteri e non essere vuoto</li>
	 *  <li>language: deve avere almeno 2 caratteri e non essere vuoto</li>
	 * @param title    il titolo del libro da validare
	 * @param type     la tipologia del libro da validare
	 * @param author   il nome dell'autore da validare
	 * @param language la lingua del libro da validare
	 * 
	 * @throws TitleException    se il titolo è nullo o vuoto
	 * @throws TypeException     se la tipologia è nulla, vuota o troppo corta
	 * @throws AuthorException   se l'autore è nullo, vuoto o troppo corto
	 * @throws LanguageException se la lingua è nulla, vuota o troppo corta
	 * 
	 * @author Viozenium
	 * @version 1.0.3
	 */
	private void validateInfo(String title, String type, String author, String language) {

		if (!isLongEnough(title, 1)) {
			log.error("Il titolo inserito non è valido: " + title);
			throw new TitleException(Messages.get("libro.titolo"));
		}
		if (!isLongEnough(type, 4)) {
			log.error("La tipologia inserita non è valida: " + type);
			throw new TypeException(Messages.get("libro.tipologia"));
		}
		if (!isLongEnough(author, 4)) {
			log.error("Autore inserito non è valido: " + author);
			throw new AuthorException(Messages.get("libro.autore"));
		}
		if (!isLongEnough(language, 2)) {
			log.error("La lingua inserita non è valida: " + language);
			throw new LanguageException(Messages.get("libro.lingua"));
		}
		
	}

	/**
	 * Verifica che un testo sia presente, non vuoto e lungo almeno {@code min} caratteri.
	 *
	 * @param text testo da verificare (può essere null)
	 * @param min  numero minimo di caratteri
	 * @return {@code true} se il testo è valido
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private boolean isLongEnough(String text, int min) {

		return text != null && !text.isBlank() && text.length() >= min;
	}

	/**
	 * Applica a un libro solo i campi diversi da null, dopo averli validati.
	 * I campi null mantengono il valore attuale.
	 *
	 * @param book     libro da modificare
	 * @param title    nuovo titolo (può essere null)
	 * @param type     nuova tipologia (può essere null)
	 * @param author   nuovo autore (può essere null)
	 * @param language nuova lingua (può essere null)
	 * @param price    nuovo prezzo (può essere null)
	 * @throws InvalidPriceException se il prezzo non è valido
	 * @throws TitleException    se il titolo è vuoto
	 * @throws TypeException     se la tipologia è vuota o troppo corta
	 * @throws AuthorException   se l'autore è vuoto o troppo corto
	 * @throws LanguageException se la lingua è vuota o troppo corta
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private void updateFields(Book book, String title, String type, String author, String language, Double price) {
		title = clean(title);
		type = clean(type);
		author = clean(author);
		language = clean(language);

		if (price != null) {
			validatePrice(price);
		}
		// per i campi non modificati si usa un valore valido: un vecchio dato non conforme non blocca la modifica
		validateInfo(
				Optional.ofNullable(title).orElse("----"), Optional.ofNullable(type).orElse("----"),
				Optional.ofNullable(author).orElse("----"), Optional.ofNullable(language).orElse("----")
				);

		Optional.ofNullable(title).ifPresent(book::setTitolo);
		Optional.ofNullable(type).ifPresent(book::setTipologia);
		Optional.ofNullable(author).ifPresent(book::setAutore);
		Optional.ofNullable(language).ifPresent(book::setLinguaggio);
		Optional.ofNullable(price).ifPresent(book::setCosto);
	}

	/**
	 * Cerca un libro tramite ISBN e segnala un errore se non esiste.
	 *
	 * @param isbnId identificativo ISBN del libro
	 * @return il libro trovato
	 * @throws BookNotFoundException se il libro non è presente nel sistema
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private Book findExisting(String isbnId) {

		Book b = finderType1(isbnId);
		if (b == null) {
			log.error("Libro non presente: " + isbnId);
			throw new BookNotFoundException(Messages.get("libro.nonPresente"));
		}
		return b;
	}

// ----------------------------------------------------- DTO OUT ----------------------------------------------------------

	/**
	 * Restituisce tutti i libri presenti nel sistema, ordinati per titolo.
	 *
	 * @return lista dei libri in formato DTO, vuota se non ce ne sono
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	public List<LibroDtoOut> findAllBooks() {

		return bookRep.findAll(Sort.by("titolo")).stream().map(this::libroDtoOut).toList();
	}

	/**
	 * Cerca i libri con i filtri indicati e restituisce una sola pagina di risultati.
	 *
	 * @param filter   filtri della ricerca, tutti facoltativi
	 * @param pageable pagina, dimensione e ordinamento richiesti
	 * @return pagina di risultati in formato DTO, vuota se nessuno corrisponde
	 * @throws SortException se il campo di ordinamento non è ammesso
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	public Page<LibroDtoOut> searchBooks(LibroFiltro filter, Pageable pageable) {

		return bookRep.findAll(matches(filter), SearchUtils.checkSort(pageable, SORT_FIELDS)).map(this::libroDtoOut);
	}

	/**
	 * Esporta in CSV tutti i libri che corrispondono ai filtri, non solo una pagina.
	 *
	 * @param filter filtri della ricerca, tutti facoltativi
	 * @param sort   ordinamento richiesto
	 * @return contenuto del file CSV
	 * @throws SortException se il campo di ordinamento non è ammesso
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Override
	@Transactional
	public String exportBooks(LibroFiltro filter, Sort sort) {

		List<List<String>> rows = searchBooks(filter, SearchUtils.allResults(sort)).stream()
				.map(b -> Arrays.asList(b.getTitolo(), b.getAutore(), b.getTipologia(), b.getLinguaggio(),
						CsvUtils.price(b.getCosto()), b.getIdentificativoIsbn(), b.getProprietario()))
				.toList();

		log.info("Libri esportati in CSV: " + rows.size());
		return CsvUtils.toCsv(List.of(Messages.get("csv.libri").split(";")), rows);
	}

	/**
	 * Traduce i filtri nelle condizioni della query. I filtri assenti vengono ignorati.
	 *
	 * @param filter filtri della ricerca
	 * @return condizioni che il libro deve rispettare
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private Specification<Book> matches(LibroFiltro filter) {

		return (book, query, cb) -> {
			List<Predicate> conditions = new ArrayList<>();

			if (SearchUtils.isPresent(filter.getText())) {
				conditions.add(cb.or(
						SearchUtils.contains(cb, book.get("titolo"), filter.getText()),
						SearchUtils.contains(cb, book.get("autore"), filter.getText()),
						SearchUtils.contains(cb, book.get("tipologia"), filter.getText()),
						SearchUtils.contains(cb, book.get("identificativoIsbn"), filter.getText())));
			}
			if (SearchUtils.isPresent(filter.getTitle())) {
				conditions.add(SearchUtils.contains(cb, book.get("titolo"), filter.getTitle()));
			}
			if (SearchUtils.isPresent(filter.getType())) {
				conditions.add(SearchUtils.contains(cb, book.get("tipologia"), filter.getType()));
			}
			if (SearchUtils.isPresent(filter.getAuthor())) {
				conditions.add(SearchUtils.contains(cb, book.get("autore"), filter.getAuthor()));
			}
			if (SearchUtils.isPresent(filter.getLanguage())) {
				conditions.add(SearchUtils.contains(cb, book.get("linguaggio"), filter.getLanguage()));
			}
			if (filter.getMinPrice() != null) {
				conditions.add(cb.ge(book.get("costo"), filter.getMinPrice()));
			}
			if (filter.getMaxPrice() != null) {
				conditions.add(cb.le(book.get("costo"), filter.getMaxPrice()));
			}
			if (filter.getAvailable() != null) {
				conditions.add(filter.getAvailable()
						? cb.isNull(book.get("proprietario"))
						: cb.isNotNull(book.get("proprietario")));
			}

			return cb.and(conditions.toArray(Predicate[]::new));
		};
	}

	/**
	 * Cerca un libro e lo restituisce in formato DTO, utilizzando caching.
	 * Ogni lingua ha la sua copia in cache, perché il DTO contiene un testo tradotto.
	 *
	 * @param title  titolo del libro
	 * @param isbnId identificativo ISBN del libro
	 * @return DTO contenente le informazioni del libro
	 * @throws BookNotFoundException se il libro non viene trovato
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Override
	@Cacheable(value = "bookCache", key = "#title + '-' + #isbnId + '-' + T(com.library.model.service.Messages).locale()")
	public LibroDtoOut findBook(String title, String isbnId) {

		log.info("Ricerca con campi: " + title + " " + isbnId);
		return libroDtoOut(finderType2(title, isbnId));
	}

	/**
	 * Modifica un libro esistente con i dati provenienti da un oggetto JSON (DTO).
	 *
	 * @param isbnId      identificativo ISBN del libro da modificare
	 * @param updatedBook DTO contenente i dati aggiornati
	 * @return DTO aggiornato del libro
	 * @throws InvalidPriceException se il prezzo non è valido
	 * @throws BookNotFoundException se il libro non esiste
	 * @throws BookAlreadyExistsException se il nuovo ISBN appartiene a un altro libro
	 * @throws IsbnException se il nuovo ISBN è vuoto
	 * @author Viozenium
	 * @version 1.0.3
	 */
	@Override
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	public LibroDtoOut modifyBookJson(String isbnId, LibroDtoIn updatedBook) {

		Book existingBook = findExisting(isbnId);

		String newIsbn = updatedBook.getIdentificativoIsbn();
		if (newIsbn != null && newIsbn.isBlank()) {
			log.error("Il codice ISBN inserito è vuoto");
			throw new IsbnException(Messages.get("libro.isbn"));
		}
		if (newIsbn != null && !newIsbn.equals(isbnId) && finderType1(newIsbn) != null) {
			log.error("il codice: " + newIsbn + " risulta già presente nel sistema");
			throw new BookAlreadyExistsException(Messages.get("libro.esistente", newIsbn));
		}

		updateFields(
				existingBook, updatedBook.getTitolo(), updatedBook.getTipologia(),
				updatedBook.getAutore(), updatedBook.getLinguaggio(), updatedBook.getCosto()
				);
		Optional.ofNullable(newIsbn).ifPresent(existingBook::setIdentificativoIsbn);

		log.info("dto modificato per intero:\n" + existingBook.toString());
		bookRep.save(existingBook);
		return libroDtoOut(existingBook);
	}

	/**
	 * Modifica un libro esistente usando parametri diretti (senza DTO in input).
	 *
	 * @param isbnId   identificativo ISBN del libro da modificare
	 * @param title    nuovo titolo (opzionale)
	 * @param type     nuova tipologia (opzionale)
	 * @param author   nuovo autore (opzionale)
	 * @param language nuova lingua (opzionale)
	 * @param price    nuovo prezzo (opzionale)
	 * @return DTO aggiornato del libro
	 * @throws InvalidPriceException se il prezzo è non valido
	 * @throws BookNotFoundException se il libro non esiste
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Override
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	public LibroDtoOut modifyBookParam(String isbnId, String title, String type, String author, String language,
			Double price) {

		Book existingBook = findExisting(isbnId);

		updateFields(existingBook, title, type, author, language, price);
		log.info("dto parametri modificati:\n" + existingBook.toString());
		bookRep.save(existingBook);
		return libroDtoOut(existingBook);
	}

	/**
	 * Converte un'entità {@code Book} in un DTO {@code LibroDtoOut}.
	 *
	 * @param b libro da convertire
	 * @return DTO contenente i dati del libro
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Override
	public LibroDtoOut libroDtoOut(Book b) {

		LibroDtoOut dto = new LibroDtoOut();

		Optional.ofNullable(b.getTitolo()).ifPresent(dto::setTitolo);
		Optional.ofNullable(b.getTipologia()).ifPresent(dto::setTipologia);
		Optional.ofNullable(b.getAutore()).ifPresent(dto::setAutore);
		Optional.ofNullable(b.getLinguaggio()).ifPresent(dto::setLinguaggio);
		Optional.ofNullable(b.getIdentificativoIsbn()).ifPresent(dto::setIdentificativoIsbn);

		if (b.getProprietario() == null) {
			dto.setProprietario(Messages.get("libro.disponibile"));
		} else {
			dto.setProprietario(b.getProprietario().getEmail());
		}

		if (b.getCosto() > 0)
			dto.setCosto(b.getCosto());

		log.info("dto Output creato: " + dto.toString());
		return dto;
	}
	
	/**
	 * Rimuove il proprietario da un libro identificato da titolo e ISBN, e restituisce un DTO aggiornato.
	 *
	 * @param user   l'utente che restituisce il libro
	 * @param title  il titolo del libro
	 * @param isbnId l'ISBN del libro
	 * @return un {@link LibroDtoOut} con il campo proprietario impostato a {@code null}
	 * @throws BookNotInPossessionException se il libro non è più dell'utente
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Override
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	public LibroDtoOut removeBookDto (User user, String title, String isbnId) {
		
		LibroDtoOut dto = findBook(title, isbnId);
		removeBook(user, title, isbnId);
		dto.setProprietario(null);
		log.info("Proprietario rimosso: " + dto.getTitolo());
		return dto;
	}
	
	/**
	 * Assegna un utente come proprietario di un libro identificato da titolo e ISBN, 
	 * e restituisce un DTO aggiornato con l'e-mail del nuovo proprietario.
	 *
	 * @param user   l'utente da assegnare come proprietario
	 * @param title  il titolo del libro
	 * @param isbnId l'ISBN del libro
	 * @return un {@link LibroDtoOut} con il campo proprietario aggiornato all'e-mail dell'utente
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Override
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	public LibroDtoOut setUserDto (User user, String title, String isbnId) {
		
		setUser(user, title, isbnId);
		LibroDtoOut dto = findBook(title, isbnId);
		dto.setProprietario(user.getEmail());
		
		log.info("Proprietario: " + dto.getProprietario());
		return dto;
	}

	/**
	 * Passa un libro da un utente a un altro. Il libro non torna mai disponibile,
	 * quindi nessun altro può prelevarlo durante il passaggio.
	 *
	 * @param from   l'utente che possiede il libro
	 * @param to     l'utente che lo riceve
	 * @param isbnId l'ISBN del libro
	 * @return un {@link LibroDtoOut} con il nuovo proprietario
	 * @throws BookNotFoundException se il libro non esiste
	 * @throws BookNotInPossessionException se il libro non è di chi lo cede
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	public LibroDtoOut transferBookDto (User from, User to, String isbnId) {

		Book b = lock(findExisting(isbnId));
		checkOwner(b, from);
		b.setProprietario(to);
		bookRep.save(b);

		log.info(b.getTitolo() + " passato da " + from.getEmail() + " a " + to.getEmail());
		return libroDtoOut(b);
	}
	

// ----------------------------------------------------- DTO IN -----------------------------------------------------------

	/**
	 * Crea un nuovo libro e lo salva nel sistema, se non esiste già.
	 *
	 * @param title    il titolo del libro
	 * @param type     la tipologia (genere) del libro
	 * @param author   l'autore del libro
	 * @param language la lingua del libro
	 * @param isbnId   l'identificativo ISBN
	 * @param price    il prezzo del libro (deve essere maggiore di 0)
	 * @throws InvalidPriceException se il prezzo è non valido
	 * @throws BookAlreadyExistsException se il libro è già presente
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Override
	public LibroDtoIn createDtoInParam(String title, String type, String author, String language, double price) {
		title = clean(title);
		type = clean(type);
		author = clean(author);
		language = clean(language);

		validatePrice(price);
		validateInfo(title, type, author, language);

		LibroDtoIn lDto = new LibroDtoIn();
		String isbn = createIsbn(title, type, author, language);
		lDto.setTitolo(title);
		lDto.setTipologia(type);
		lDto.setAutore(author);
		lDto.setLinguaggio(language);
		lDto.setIdentificativoIsbn(isbn);
		lDto.setCosto(price);
		
		log.info("libro dto creato:\n" + lDto.toString());

		createBook(title, type, author, language, isbn, price);

		return lDto;
	}

}

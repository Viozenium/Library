package com.library.model.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.library.model.dto.LibroDtoOut;
import com.library.model.dto.StoricoDto;
import com.library.model.dto.UserDtoIn;
import com.library.model.dto.UserDtoOut;
import com.library.model.dto.UserFiltro;
import com.library.model.entity.AzioneUtente;
import com.library.model.entity.Book;
import com.library.model.entity.User;
import com.library.model.exception.BookNotInPossessionException;
import com.library.model.exception.MaxBooksException;
import com.library.model.exception.SortException;
import com.library.model.exception.UserAlreadyExistException;
import com.library.model.exception.UserDataException;
import com.library.model.exception.UserNotFoundException;
import com.library.model.repo.UserRepository;

import jakarta.persistence.criteria.Predicate;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@EnableCaching
@Service
public class UserServ implements UserServImpl {

	/** Campi su cui si possono ordinare i risultati della ricerca. */
	private static final Set<String> SORT_FIELDS = Set.of("nome", "cognome", "email");

	/** Formato minimo di un'email: nome@dominio.estensione, senza spazi. */
	private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+");

	@Autowired
	UserRepository userRep;
	@Autowired
	BookServ bs;
	@Autowired
	HistoryServ history;

// ----------------------------------------------------- USER -------------------------------------------------------------

	/**
	 * Crea e salva un nuovo utente nel database, se non già presente.
	 *
	 * @param name    il nome dell'utente
	 * @param surname il cognome dell'utente
	 * @param email   l'email dell'utente
	 * @throws UserAlreadyExistException se un utente con la stessa email esiste già
	 *                                   nel sistema
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Transactional
	private void createUser(String name, String surname, String email) {
		User p = User.builder().nome(name).cognome(surname).email(email).build();

		if (userRep.existsByEmail(email)) {
			log.error("Email " + email + " già registrata nel sistema");
			throw new UserAlreadyExistException(Messages.get("utente.emailEsistente"));
		}
		log.info("Utente creato: " + p.toString());
		userRep.save(p);
		history.registerEvent(p, AzioneUtente.REGISTRAZIONE);
	}

	/**
	 * Recupera un oggetto {@code User} dal database tramite email.
	 *
	 * @param email l'email dell'utente da cercare
	 * @return l'oggetto {@code User} corrispondente
	 * @throws UserNotFoundException se non viene trovato alcun utente con
	 *                               quell'email
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private User finder(String email) {

		return checkFound(userRep.findByEmail(email), email);
	}

	/**
	 * Come {@code finder}, ma blocca l'utente fino alla fine dell'operazione: le richieste
	 * contemporanee che cambiano i suoi libri vengono eseguite una alla volta.
	 *
	 * @param email l'email dell'utente da cercare
	 * @return l'oggetto {@code User} corrispondente
	 * @throws UserNotFoundException se non viene trovato alcun utente con quell'email
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private User finderWithLock(String email) {

		return checkFound(userRep.findWithLockByEmail(email), email);
	}

	/**
	 * Segnala un errore se la ricerca di un utente non ha dato risultati.
	 *
	 * @param user  risultato della ricerca (può essere null)
	 * @param email l'email cercata
	 * @return l'utente trovato
	 * @throws UserNotFoundException se l'utente non esiste
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private User checkFound(User user, String email) {

		if (user == null) {
			
			log.error("Utente con email: " + email + " non risulta registrato");
			throw new UserNotFoundException(Messages.get("utente.nonRegistrato", email));
		}
		log.info("Utente trovato con email. " + email);
		return user;
	}

	/**
	 * Rimuove un utente dal sistema e tutti i libri attualmente in suo possesso.
	 * <p>
	 * Se l'utente possiede libri, questi verranno rimossi prima di cancellare
	 * l'utente.
	 * </p>
	 *
	 * @param email l'email dell'utente da rimuovere
	 * @return messaggio di conferma dell'operazione
	 * @throws UserNotFoundException se l'utente non è registrato
	 * @author Viozenium
	 * @version 1.0.4
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public String removeUser(String email) {

		User u = finderWithLock(email);

		returnAllBooks(u);
		userRep.delete(u);
		log.info("Utente con email: " + email + " rimosso");
		return Messages.get("conferma.utente.rimosso", email);
	}

	/**
	 * Restituisce tutti i libri di un utente, che tornano disponibili.
	 *
	 * @param user l'utente, già bloccato con {@code finderWithLock}
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private void returnAllBooks(User user) {

		for (Book b : user.getBooksInPossession()) {
			bs.removeBookDto(user, b.getTitolo(), b.getIdentificativoIsbn());
		}
		user.getBooksInPossession().clear();
	}

	/**
	 * Rimuove più utenti in una sola operazione; i loro libri tornano disponibili.
	 * Un'email ripetuta conta una volta sola. Se un utente non esiste non ne viene
	 * rimosso nessuno e l'errore indica quale.
	 *
	 * @param emails email degli utenti da rimuovere
	 * @return numero di utenti rimossi
	 * @throws UserNotFoundException se un utente non è registrato
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public int removeUsers(List<String> emails) {

		Set<String> unique = new LinkedHashSet<>(emails);
		unique.forEach(this::removeUser);
		return unique.size();
	}

	/**
	 * Controlla che i dati di un nuovo utente siano presenti e che l'email sia valida.
	 *
	 * @param name    il nome dell'utente
	 * @param surname il cognome dell'utente
	 * @param email   l'email dell'utente
	 * @throws UserDataException se un dato manca o l'email non è valida
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private void validateUser(String name, String surname, String email) {

		if (name == null || name.isBlank()) {
			log.error("Il nome inserito non è valido: " + name);
			throw new UserDataException(Messages.get("utente.nome"));
		}
		if (surname == null || surname.isBlank()) {
			log.error("Il cognome inserito non è valido: " + surname);
			throw new UserDataException(Messages.get("utente.cognome"));
		}
		validateEmail(email);
	}

	/**
	 * Controlla il formato di un'email.
	 *
	 * @param email email da controllare
	 * @throws UserDataException se l'email manca o non è valida
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private void validateEmail(String email) {

		if (email == null || !EMAIL.matcher(email).matches()) {
			log.error("L'email inserita non è valida: " + email);
			throw new UserDataException(Messages.get("utente.email"));
		}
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

// ----------------------------------------------------- USERDTOOUT -------------------------------------------------------

	/**
	 * Assegna un libro a un utente se non ha superato il limite massimo consentito.
	 * <p>
	 * Un utente non può avere più di 5 libri contemporaneamente.
	 * </p>
	 *
	 * @param email l'email dell'utente
	 * @param title il titolo del libro
	 * @param isbn  il codice ISBN del libro
	 * @return l'oggetto {@code UserDtoOut} aggiornato dopo l'assegnazione
	 * @throws MaxBooksException se l'utente ha già raggiunto il limite massimo
	 * @author Viozenium
	 * @version 1.0.3
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public UserDtoOut bookAssignment(String email, String title, String isbn) {

		User u = finderWithLock(email);
		checkLimit(u);

		UserDtoOut dto = userDtoOut(u);
		dto.getBooksInPossession().add(bs.setUserDto(u, title, isbn));
		userRep.save(u);
		history.registerBook(u, AzioneUtente.LIBRO_PRESO, title, isbn, null);
		
		log.info("Dto con email: " + email + " ha prelevato con successo: " + title);
		return dto;
	}

	/**
	 * Passa un libro da un utente a un altro, senza doverlo prima restituire.
	 * <p>
	 * Anche chi riceve il libro non può averne più di 5.
	 * </p>
	 *
	 * @param fromEmail l'email dell'utente che possiede il libro
	 * @param toEmail   l'email dell'utente che lo riceve
	 * @param isbn      il codice ISBN del libro
	 * @return l'oggetto {@code UserDtoOut} di chi ha ricevuto il libro
	 * @throws UserNotFoundException se uno dei due utenti non è registrato
	 * @throws UserDataException se i due utenti sono la stessa persona
	 * @throws MaxBooksException se chi riceve ha già raggiunto il limite massimo
	 * @throws BookNotInPossessionException se il libro non è di chi lo cede
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public UserDtoOut transferBook(String fromEmail, String toEmail, String isbn) {

		User from = finder(fromEmail);
		User to = finderWithLock(toEmail);

		if (from.getId().equals(to.getId())) {
			log.error("Passaggio del libro " + isbn + " allo stesso utente: " + toEmail);
			throw new UserDataException(Messages.get("utente.stessoUtente"));
		}
		checkLimit(to);

		UserDtoOut dto = userDtoOut(to);
		LibroDtoOut book = bs.transferBookDto(from, to, isbn);
		dto.getBooksInPossession().add(book);
		history.registerBook(from, AzioneUtente.LIBRO_CEDUTO, book.getTitolo(), isbn, to);
		history.registerBook(to, AzioneUtente.LIBRO_RICEVUTO, book.getTitolo(), isbn, from);

		log.info("Libro " + isbn + " passato da " + fromEmail + " a " + toEmail);
		return dto;
	}

	/**
	 * Verifica che un utente possa avere un altro libro.
	 *
	 * @param user l'utente da controllare
	 * @throws MaxBooksException se l'utente ha già raggiunto il limite massimo
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private void checkLimit(User user) {

		if (user.canBorrowMoreBooks()) {

			log.error("Utente con email: " + user.getEmail() + " ha superato il massimo numero di libri in possesso");
			throw new MaxBooksException(Messages.get("utente.limiteLibri"));
		}
	}

	/**
	 * Rimuove un libro in possesso dell'utente in base al titolo fornito.
	 *
	 * @param email    l'email dell'utente
	 * @param bookName il titolo del libro da rimuovere
	 * @return l'oggetto {@code UserDtoOut} aggiornato
	 * @throws BookNotInPossessionException se il libro non è tra quelli in possesso
	 *                                      dell'utente
	 * @author Viozenium
	 * @version 1.0.4
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public UserDtoOut removeBook(String email, String bookName) {

		User user = finder(email);
		UserDtoOut u = userDtoOut(user);

		for (int i = 0; i < u.getBooksInPossession().size(); i++) {

			if (u.getBooksInPossession().get(i).getTitolo().equals(bookName)) {
				bs.removeBookDto(user, u.getBooksInPossession().get(i).getTitolo(),
						u.getBooksInPossession().get(i).getIdentificativoIsbn());
				history.registerBook(user, AzioneUtente.LIBRO_RESTITUITO, bookName,
						u.getBooksInPossession().get(i).getIdentificativoIsbn(), null);
				u.getBooksInPossession().remove(i);
				
				log.info("libro: " + bookName + " rimosso da: " + email);
				return u;
			}

		}
		log.error("Il libro " + bookName + " non è in possesso a " + email);
		throw new BookNotInPossessionException(Messages.get("utente.libroNonPosseduto"));
	}

	/**
	 * Resetta un utente: restituisce tutti i libri in suo possesso.
	 * Nome, cognome ed email restano invariati.
	 *
	 * @param email l'email dell'utente da resettare
	 * @return l'oggetto {@code UserDtoOut} aggiornato, senza libri
	 * @throws UserNotFoundException se l'utente non è registrato
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public UserDtoOut resetUser(String email) {

		User user = finderWithLock(email);
		List<Book> returned = List.copyOf(user.getBooksInPossession());
		returnAllBooks(user);

		returned.forEach(b -> history.registerBook(user, AzioneUtente.LIBRO_RESTITUITO, b.getTitolo(),
				b.getIdentificativoIsbn(), null));
		if (!returned.isEmpty()) {
			history.registerEvent(user, AzioneUtente.RESET);
		}
		log.info("Utente con email: " + email + " resettato");
		return userDtoOut(user);
	}

	/**
	 * Modifica i dati dell'utente specificato tramite parametri testuali.
	 *
	 * @param name    il nuovo nome (opzionale)
	 * @param surname il nuovo cognome (opzionale)
	 * @param email   l'email dell'utente da modificare
	 * @return l'oggetto {@code UserDtoOut} aggiornato
	 * @throws UserNotFoundException se l'utente non è presente nel sistema con
	 *                               l'email fornita
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public UserDtoOut modifyUserParams(String name, String surname, String email) {

		User user = finder(email);

		modifyUser(user, name, surname, email);

		userRep.save(user);
		
		log.info("Utente correttamente modidiciato:" + user.toString());
		return userDtoOut(user);
	}

	/**
	 * Modifica i dati dell'utente specificato utilizzando un oggetto
	 * {@code UserDtoIn}.
	 *
	 * @param email  l'email dell'utente da aggiornare
	 * @param uDtoIn oggetto contenente i nuovi valori da aggiornare
	 * @return l'oggetto {@code UserDtoOut} aggiornato
	 * @throws UserNotFoundException se l'utente non è presente nel sistema con
	 *                               l'email fornita
	 * @throws UserAlreadyExistException se la nuova email è già usata da un altro utente
	 * @throws UserDataException se la nuova email non è valida
	 * @author Viozenium
	 * @version 1.0.3
	 */
	@Transactional
	@CacheEvict(cacheNames = {"bookCache", "userCache"}, allEntries = true)
	@Override
	public UserDtoOut modifyUserJson(String email, UserDtoIn uDtoIn) {

		User user = finder(email);

		String newEmail = uDtoIn.getEmail();
		if (newEmail != null && !newEmail.equals(user.getEmail())) {
			validateEmail(newEmail);
		}
		if (newEmail != null && !newEmail.equals(user.getEmail()) && userRep.existsByEmail(newEmail)) {
			log.error("Email " + newEmail + " già registrata nel sistema");
			throw new UserAlreadyExistException(Messages.get("utente.emailEsistente"));
		}

		modifyUser(user, uDtoIn.getName(), uDtoIn.getSurname(), uDtoIn.getEmail());

		userRep.save(user);
		log.info("Utente dto correttamente modificato");
		return userDtoOut(user);
	}

	/**
	 * Modifica i parametri dell'oggetto {@code User} solo se i valori non sono
	 * null, e registra nello storico quelli che cambiano davvero.
	 *
	 * @param user    l'oggetto utente da modificare
	 * @param name    il nuovo nome (può essere null)
	 * @param surname il nuovo cognome (può essere null)
	 * @param email   il nuovo indirizzo email (può essere null)
	 * @author Viozenium
	 * @version 1.0.1
	 */
	private void modifyUser(User user, String name, String surname, String email) {

		change(user, AzioneUtente.NOME_MODIFICATO, user.getNome(), name, user::setNome);
		change(user, AzioneUtente.COGNOME_MODIFICATO, user.getCognome(), surname, user::setCognome);
		change(user, AzioneUtente.EMAIL_MODIFICATA, user.getEmail(), email, user::setEmail);

	}

	/**
	 * Modifica un dato dell'utente e lo registra nello storico, solo se cambia davvero.
	 *
	 * @param user     l'utente da modificare
	 * @param action   il dato da modificare
	 * @param oldValue valore attuale
	 * @param newValue valore nuovo (null se non va modificato)
	 * @param setter   metodo che imposta il nuovo valore
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private void change(User user, AzioneUtente action, String oldValue, String newValue, Consumer<String> setter) {

		if (newValue != null && !newValue.equals(oldValue)) {
			setter.accept(newValue);
			history.registerChange(user, action, oldValue, newValue);
		}
	}

	/**
	 * Converte un oggetto {@code User} in un oggetto {@code UserDtoOut}, includendo
	 * i libri in possesso.
	 *
	 * @param u l'oggetto {@code User} da convertire
	 * @return l'oggetto {@code UserDtoOut} risultante
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private UserDtoOut userDtoOut(User u) {

		UserDtoOut dto = new UserDtoOut();

		Optional.ofNullable(u.getNome()).ifPresent(dto::setName);
		Optional.ofNullable(u.getCognome()).ifPresent(dto::setSurname);
		Optional.ofNullable(u.getEmail()).ifPresent(dto::setEmail);
		Optional.ofNullable(u.getBooksInPossession())
				.map(list -> list.stream().map(bs::libroDtoOut).collect(Collectors.toList()))
				.ifPresent(dto::setBooksInPossession);

		log.info("Utente dto: " + dto.toString());
		return dto;
	}

	/**
	 * Restituisce tutti gli utenti registrati con i libri in loro possesso,
	 * ordinati per cognome e nome.
	 *
	 * @return lista degli utenti in formato DTO, vuota se non ce ne sono
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Transactional
	@Override
	public List<UserDtoOut> findAllUsers() {

		return userRep.findAll(Sort.by("cognome", "nome")).stream().map(this::userDtoOut).toList();
	}

	/**
	 * Cerca gli utenti con i filtri indicati e restituisce una sola pagina di risultati.
	 *
	 * @param filter   filtri della ricerca, tutti facoltativi
	 * @param pageable pagina, dimensione e ordinamento richiesti
	 * @return pagina di risultati in formato DTO, vuota se nessuno corrisponde
	 * @throws SortException se il campo di ordinamento non è ammesso
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Transactional
	@Override
	public Page<UserDtoOut> searchUsers(UserFiltro filter, Pageable pageable) {

		return userRep.findAll(matches(filter), SearchUtils.checkSort(pageable, SORT_FIELDS)).map(this::userDtoOut);
	}

	/**
	 * Esporta in CSV tutti gli utenti che corrispondono ai filtri, non solo una pagina.
	 * I titoli dei libri in possesso sono nella stessa cella, separati da " | ".
	 *
	 * @param filter filtri della ricerca, tutti facoltativi
	 * @param sort   ordinamento richiesto
	 * @return contenuto del file CSV
	 * @throws SortException se il campo di ordinamento non è ammesso
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Transactional
	@Override
	public String exportUsers(UserFiltro filter, Sort sort) {

		List<List<String>> rows = searchUsers(filter, SearchUtils.allResults(sort)).stream()
				.map(u -> Arrays.asList(u.getName(), u.getSurname(), u.getEmail(),
						String.valueOf(u.getBooksInPossession().size()),
						u.getBooksInPossession().stream().map(LibroDtoOut::getTitolo).collect(Collectors.joining(" | "))))
				.toList();

		log.info("Utenti esportati in CSV: " + rows.size());
		return CsvUtils.toCsv(List.of(Messages.get("csv.utenti").split(";")), rows);
	}

	/**
	 * Traduce i filtri nelle condizioni della query. I filtri assenti vengono ignorati.
	 *
	 * @param filter filtri della ricerca
	 * @return condizioni che l'utente deve rispettare
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private Specification<User> matches(UserFiltro filter) {

		return (user, query, cb) -> {
			List<Predicate> conditions = new ArrayList<>();

			if (SearchUtils.isPresent(filter.getText())) {
				conditions.add(cb.or(
						SearchUtils.contains(cb,
								cb.concat(cb.concat(user.get("nome"), " "), user.get("cognome")), filter.getText()),
						SearchUtils.contains(cb, user.get("email"), filter.getText())));
			}
			if (SearchUtils.isPresent(filter.getNome())) {
				conditions.add(SearchUtils.contains(cb, user.get("nome"), filter.getNome()));
			}
			if (SearchUtils.isPresent(filter.getCognome())) {
				conditions.add(SearchUtils.contains(cb, user.get("cognome"), filter.getCognome()));
			}
			if (SearchUtils.isPresent(filter.getEmail())) {
				conditions.add(SearchUtils.contains(cb, user.get("email"), filter.getEmail()));
			}

			return cb.and(conditions.toArray(Predicate[]::new));
		};
	}

	/**
	 * Recupera un utente dal sistema e restituisce un oggetto {@code UserDtoOut}
	 * contenente le sue informazioni.
	 *
	 * @param email l'email dell'utente da cercare
	 * @return l'oggetto {@code UserDtoOut} corrispondente all'utente
	 * @throws UserNotFoundException se l'utente non è registrato con l'email
	 *                               fornita
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Transactional
	@Override
	@Cacheable(value = "userCache", key = "#email")
	public UserDtoOut findUser(String email) {

		User user = finder(email);

		log.info("Utente con email: " + email + " trovato");
		return userDtoOut(user);
	}

	/**
	 * Restituisce una pagina dello storico delle modifiche di un utente, dalla più recente.
	 *
	 * @param email l'email dell'utente
	 * @param page  numero della pagina, a partire da 0
	 * @param size  numero di voci per pagina
	 * @return pagina di voci dello storico, vuota se non ce ne sono
	 * @throws UserNotFoundException se l'utente non è registrato
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Transactional
	@Override
	public Page<StoricoDto> findHistory(String email, int page, int size) {

		return history.findHistory(finder(email), page, size);
	}

// ----------------------------------------------------- USERDTOIN --------------------------------------------------------

	/**
	 * Crea un nuovo utente nel sistema e restituisce un oggetto {@code UserDtoIn}
	 * con i dati forniti.
	 * <p>
	 * L'operazione viene eseguita solo se i dati sono validi e l'email non è già registrata.
	 * </p>
	 *
	 * @param name    il nome dell'utente
	 * @param surname il cognome dell'utente
	 * @param email   l'email dell'utente
	 * @return l'oggetto {@code UserDtoIn} creato
	 * @throws UserAlreadyExistException se l'email è già presente nel sistema
	 *                                   utenti
	 * @throws UserDataException se un dato manca o l'email non è valida
	 * @author Viozenium
	 * @version 1.0.2
	 */
	@Override
	@Transactional
	public UserDtoIn createDtoin(String name, String surname, String email) {

		name = clean(name);
		surname = clean(surname);
		email = clean(email);
		validateUser(name, surname, email);

		UserDtoIn u = UserDtoIn.builder().name(name).surname(surname).email(email).build();
		createUser(name, surname, email);
		log.info("Utente DTO creato");
		return u;
	}

	/**
	 * Registra più utenti in una sola operazione.
	 * Se un utente non è valido non ne viene salvato nessuno e l'errore indica quale correggere.
	 *
	 * @param newUsers utenti da registrare
	 * @return numero di utenti registrati
	 * @throws UserDataException se un utente contiene dati non validi
	 * @throws UserAlreadyExistException se un'email è già registrata o ripetuta nella lista
	 * @author Viozenium
	 * @version 1.0.1
	 */
	@Override
	@Transactional
	public int createListUserJson(List<UserDtoIn> newUsers) {

		int position = 0;
		for (UserDtoIn newUser : newUsers) {
			position++;
			if (newUser == null) {
				throw new UserDataException(Messages.get("utente.lista.vuoto", position));
			}
			try {
				createDtoin(newUser.getName(), newUser.getSurname(), newUser.getEmail());
			} catch (UserAlreadyExistException e) {
				throw new UserAlreadyExistException(
						Messages.get("utente.lista.errore", position, newUser.getEmail(), e.getMessage()), e);
			} catch (UserDataException e) {
				throw new UserDataException(
						Messages.get("utente.lista.errore", position, newUser.getEmail(), e.getMessage()), e);
			}
		}
		return newUsers.size();
	}

}

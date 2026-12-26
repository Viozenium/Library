package com.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.library.model.dto.LibroDtoIn;
import com.library.model.dto.StoricoDto;
import com.library.model.dto.UserDtoIn;
import com.library.model.entity.AzioneUtente;
import com.library.model.entity.Book;
import com.library.model.entity.User;
import com.library.model.exception.BookAlreadyAssignedException;
import com.library.model.exception.BookAlreadyExistsException;
import com.library.model.exception.BookNotFoundException;
import com.library.model.exception.BookNotInPossessionException;
import com.library.model.exception.MaxBooksException;
import com.library.model.exception.UserAlreadyExistException;
import com.library.model.exception.UserNotFoundException;
import com.library.model.repo.BookRepository;
import com.library.model.repo.UserHistoryRepository;
import com.library.model.repo.UserRepository;
import com.library.model.service.BookServ;
import com.library.model.service.UserServ;

/**
 * Test con contesto Spring reale (cache, transazioni e vincoli del database),
 * su un database H2 in memoria: non serve PostgreSQL.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:integrazione")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class LibraryIntegrationTest {

	@Autowired
	private BookServ books;
	@Autowired
	private UserServ users;
	@Autowired
	private BookRepository bookRep;
	@Autowired
	private UserRepository userRep;
	@Autowired
	private UserHistoryRepository historyRep;
	@Autowired
	private MockMvc mvc;
	@Autowired
	private TransactionTemplate tx;

	private String creaLibro(String titolo) {
		return books.createDtoInParam(titolo, "Romanzo", "Autore", "Italiano", 10).getIdentificativoIsbn();
	}

	// ---------------------------------------- CACHE ----------------------------------------

	@Test
	void findBook_mostraIlPrezzoAggiornato() {
		String isbn = creaLibro("Cache prezzo");
		assertEquals(10, books.findBook("Cache prezzo", isbn).getCosto());

		books.modifyBookParam(isbn, null, null, null, null, 99.0);

		assertEquals(99, books.findBook("Cache prezzo", isbn).getCosto());
	}

	@Test
	void findBook_nonTrovaUnLibroEliminato() {
		String isbn = creaLibro("Cache elimina");
		books.findBook("Cache elimina", isbn);

		books.deleteBook(isbn);

		assertThrows(BookNotFoundException.class, () -> books.findBook("Cache elimina", isbn));
	}

	@Test
	void acquistoERestituzione_aggiornanoLibroEUtente() {
		String isbn = creaLibro("Cache acquisto");
		users.createDtoin("Anna", "Rossi", "cache@test.it");
		books.findBook("Cache acquisto", isbn);
		users.findUser("cache@test.it");

		users.bookAssignment("cache@test.it", "Cache acquisto", isbn);
		assertEquals("cache@test.it", books.findBook("Cache acquisto", isbn).getProprietario());
		assertEquals(1, users.findUser("cache@test.it").getBooksInPossession().size());

		users.removeBook("cache@test.it", "Cache acquisto");
		assertEquals("Non venduto", books.findBook("Cache acquisto", isbn).getProprietario());
		assertEquals(0, users.findUser("cache@test.it").getBooksInPossession().size());
	}

	@Test
	void cambioEmail_aggiornaIlProprietarioDelLibro() {
		String isbn = creaLibro("Cache email");
		users.createDtoin("Anna", "Rossi", "vecchia@test.it");
		users.bookAssignment("vecchia@test.it", "Cache email", isbn);
		books.findBook("Cache email", isbn);
		users.findUser("vecchia@test.it");

		users.modifyUserJson("vecchia@test.it", UserDtoIn.builder().email("nuova@test.it").build());

		assertEquals("nuova@test.it", books.findBook("Cache email", isbn).getProprietario());
		assertThrows(UserNotFoundException.class, () -> users.findUser("vecchia@test.it"));
	}

	// ------------------------------------- PROPRIETARIO ------------------------------------

	@Test
	void unLibroAssegnatoNonSiPuoRiassegnare() {
		String isbn = creaLibro("Proprietario");
		users.createDtoin("Anna", "Rossi", "primo@test.it");
		users.createDtoin("Luca", "Verdi", "secondo@test.it");
		users.bookAssignment("primo@test.it", "Proprietario", isbn);

		assertThrows(BookAlreadyAssignedException.class,
				() -> users.bookAssignment("secondo@test.it", "Proprietario", isbn));
		assertThrows(BookAlreadyAssignedException.class,
				() -> users.bookAssignment("primo@test.it", "Proprietario", isbn));
		assertEquals("primo@test.it", books.findBook("Proprietario", isbn).getProprietario());

		// dopo l'eliminazione del proprietario il libro torna disponibile
		users.removeUser("primo@test.it");
		users.bookAssignment("secondo@test.it", "Proprietario", isbn);
		assertEquals("secondo@test.it", books.findBook("Proprietario", isbn).getProprietario());
	}

	// ----------------------------------------- ISBN ----------------------------------------

	@Test
	void libriDiversiConLeStesseInizialiHannoIsbnDiversi() {
		String hamlet = books.createDtoInParam("Hamlet", "Dramma", "Shakespeare", "Inglese", 10).getIdentificativoIsbn();
		String harry = books.createDtoInParam("Harry", "Distopia", "Simenon", "Italiano", 10).getIdentificativoIsbn();

		assertNotEquals(hamlet, harry);
		assertThrows(BookAlreadyExistsException.class,
				() -> books.createDtoInParam("Hamlet", "Dramma", "Shakespeare", "Inglese", 12));
	}

	@Test
	void unLibroConIsbnDelVecchioFormatoNonVieneDuplicato() {
		bookRep.save(Book.builder().titolo("Emma").tipologia("Romanzo").autore("Austen").linguaggio("Inglese")
				.costo(7).identificativoIsbn("Em-RAI").build());

		assertThrows(BookAlreadyExistsException.class,
				() -> books.createDtoInParam("Emma", "Romanzo", "Austen", "Inglese", 7));
	}

	// --------------------------------------- DUPLICATI -------------------------------------

	@Test
	void emailGiaUsata_nonSiPuoAssegnareConUnaModifica() {
		users.createDtoin("Anna", "Rossi", "a@test.it");
		users.createDtoin("Luca", "Verdi", "b@test.it");

		assertThrows(UserAlreadyExistException.class,
				() -> users.modifyUserJson("b@test.it", UserDtoIn.builder().email("a@test.it").build()));
		// la propria email resta valida
		assertEquals("Marco", users.modifyUserJson("b@test.it",
				UserDtoIn.builder().name("Marco").email("b@test.it").build()).getName());

		assertThrows(DataIntegrityViolationException.class,
				() -> userRep.saveAndFlush(User.builder().nome("X").email("a@test.it").build()));
	}

	@Test
	void isbnGiaUsato_nonSiPuoAssegnareConUnaModifica() {
		String primo = creaLibro("Duplicato uno");
		String secondo = creaLibro("Duplicato due");
		LibroDtoIn modifica = new LibroDtoIn();
		modifica.setCosto(5.0);
		modifica.setIdentificativoIsbn(primo);

		assertThrows(BookAlreadyExistsException.class, () -> books.modifyBookJson(secondo, modifica));
		// il proprio ISBN resta valido
		assertEquals(5, books.modifyBookJson(primo, modifica).getCosto());

		assertThrows(DataIntegrityViolationException.class,
				() -> bookRep.saveAndFlush(Book.builder().titolo("X").identificativoIsbn(primo).build()));
	}

	// -------------------------------------- VALIDAZIONE ------------------------------------

	@Test
	void campiVuoti_vengonoRifiutati() throws Exception {
		mvc.perform(post("/api/users/create").param("nome", " ").param("cognome", "").param("email", ""))
				.andExpect(status().isBadRequest());

		users.createDtoin("Anna", "Rossi", "valida@test.it");
		mvc.perform(patch("/api/users/modify/param").param("email", "valida@test.it").param("nome", " "))
				.andExpect(status().isBadRequest());
		mvc.perform(patch("/api/users/modify/json").param("email", "valida@test.it")
				.contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void campiOpzionali_siPossonoOmettere() throws Exception {
		users.createDtoin("Anna", "Rossi", "opzionale@test.it");
		mvc.perform(patch("/api/users/modify/param").param("email", "opzionale@test.it").param("nome", "Sara"))
				.andExpect(status().isOk());
		mvc.perform(patch("/api/users/modify/json").param("email", "opzionale@test.it")
				.contentType(MediaType.APPLICATION_JSON).content("{\"surname\":\"Neri\"}"))
				.andExpect(status().isOk());
		assertEquals("Sara", users.findUser("opzionale@test.it").getName());
		assertEquals("Neri", users.findUser("opzionale@test.it").getSurname());
	}

	// ------------------------------------ MODIFICA LIBRO -----------------------------------

	@Test
	void modificaLibro_senzaPrezzoMantieneIlPrezzo() throws Exception {
		String isbn = creaLibro("Prezzo opzionale");

		mvc.perform(patch("/api/books/modify/param").param("isbnId", isbn).param("author", "Calvino"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.autore").value("Calvino"))
				.andExpect(jsonPath("$.costo").value(10.0));
		mvc.perform(patch("/api/books/modify/{isbn}", isbn).contentType(MediaType.APPLICATION_JSON)
				.content("{\"linguaggio\":\"Inglese\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.linguaggio").value("Inglese"))
				.andExpect(jsonPath("$.costo").value(10.0));
	}

	@Test
	void modificaLibro_rifiutaCampiNonValidi() throws Exception {
		String isbn = creaLibro("Campi validati");

		for (String campo : new String[] { "title", "type", "author", "language" }) {
			mvc.perform(patch("/api/books/modify/param").param("isbnId", isbn).param(campo, " "))
					.andExpect(status().isBadRequest());
		}
		mvc.perform(patch("/api/books/modify/param").param("isbnId", isbn).param("price", "0"))
				.andExpect(status().isBadRequest());
		mvc.perform(patch("/api/books/modify/{isbn}", isbn).contentType(MediaType.APPLICATION_JSON)
				.content("{\"identificativoIsbn\":\"\"}"))
				.andExpect(status().isBadRequest());
		assertEquals("Autore", books.findBook("Campi validati", isbn).getAutore());
	}

	// ------------------------------------ CREAZIONE LIBRO ----------------------------------

	@Test
	void creaLibro_conTitoloVuotoOMancante() throws Exception {
		mvc.perform(post("/api/books/create").param("title", "").param("type", "Romanzo").param("author", "Autore")
				.param("language", "Italiano").param("price", "10")).andExpect(status().isBadRequest());
		mvc.perform(post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON)
				.content("[{\"tipologia\":\"Romanzo\",\"costo\":5}]")).andExpect(status().isBadRequest());
	}

	@Test
	void creaLista_seUnLibroNonEValidoNonNeSalvaNessuno() throws Exception {
		long prima = bookRep.count();

		// il secondo libro non ha il prezzo
		mvc.perform(post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON).content("""
				[{"titolo":"Lista uno","tipologia":"Romanzo","autore":"Autore","linguaggio":"Italiano","costo":9},
				 {"titolo":"Lista due","tipologia":"Romanzo","autore":"Autore","linguaggio":"Italiano"}]"""))
				.andExpect(status().isBadRequest());

		assertEquals(prima, bookRep.count());
	}

	// ---------------------------------------- ERRORI ---------------------------------------

	@Test
	void erroriConIlCodiceHttpCorretto() throws Exception {
		mvc.perform(get("/api/books/find").param("title", "Manca").param("isbnId", "X"))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Libro non trovato"));
		mvc.perform(patch("/api/books/modify/param").param("isbnId", "X").param("price", "5"))
				.andExpect(status().isNotFound());
		mvc.perform(patch("/api/books/modify/X").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isNotFound());
		mvc.perform(delete("/api/books/remove").param("isbnId", "X")).andExpect(status().isNotFound());
		mvc.perform(get("/api/users/find").param("email", "manca@test.it")).andExpect(status().isNotFound());

		String isbn = creaLibro("Errori http");
		users.createDtoin("Anna", "Rossi", "errori@test.it");
		mvc.perform(post("/api/users/create").param("nome", "Anna").param("cognome", "Rossi")
				.param("email", "errori@test.it")).andExpect(status().isConflict());
		mvc.perform(patch("/api/users/remove").param("email", "errori@test.it").param("nomeLibro", "Errori http"))
				.andExpect(status().isConflict());
		users.bookAssignment("errori@test.it", "Errori http", isbn);
		mvc.perform(patch("/api/users/buy").param("email", "errori@test.it").param("bookName", "Errori http")
				.param("codiceISBN", isbn)).andExpect(status().isConflict());
	}

	@Test
	void swagger_generaLaDocumentazione() throws Exception {
		org.springframework.test.web.servlet.ResultActions docs = mvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk());

		// gli endpoint che ricevono una lista mostrano un esempio con piu' elementi
		for (String indirizzo : new String[] { "/api/books/createList/", "/api/books/removeList",
				"/api/users/createList", "/api/users/removeList" }) {
			String corpo = "$.paths['" + indirizzo + "'].post.requestBody.content['application/json']";
			docs.andExpect(jsonPath(corpo + ".schema.type").value("array"))
					.andExpect(jsonPath(corpo + ".example.length()").value(2));
		}
		// ogni operazione permette di scegliere la lingua della risposta
		String lingua = "$.paths['/api/books/all'].get.parameters[0]";
		docs.andExpect(jsonPath(lingua + ".name").value("Accept-Language"))
				.andExpect(jsonPath(lingua + ".schema.enum").value(soloQuesti("it", "en")));
	}

	@Test
	void elenchi_mostranoLibriEUtentiAggiornati() throws Exception {
		String isbn = creaLibro("Elenco beta");
		creaLibro("Elenco alfa");
		creaLibro("Elenco gamma");
		users.createDtoin("Anna", "Elenco", "elenco1@test.it");
		users.createDtoin("Bea", "Elenco", "elenco2@test.it");
		users.bookAssignment("elenco1@test.it", "Elenco beta", isbn);
		users.bookAssignment("elenco1@test.it", "Elenco gamma",
				bookRep.findAll().stream().filter(b -> b.getTitolo().equals("Elenco gamma")).findFirst().orElseThrow()
						.getIdentificativoIsbn());

		mvc.perform(get("/api/books/all")).andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.titolo =~ /Elenco .*/)].titolo")
						.value(org.hamcrest.Matchers.contains("Elenco alfa", "Elenco beta", "Elenco gamma")))
				.andExpect(jsonPath("$[?(@.titolo == 'Elenco beta')].proprietario").value("elenco1@test.it"));
		// un utente con due libri compare una volta sola
		mvc.perform(get("/api/users/all")).andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.surname == 'Elenco')].email")
						.value(org.hamcrest.Matchers.contains("elenco1@test.it", "elenco2@test.it")))
				.andExpect(jsonPath("$[?(@.email == 'elenco1@test.it')].booksInPossession.length()").value(2));

		users.removeUser("elenco1@test.it");
		mvc.perform(get("/api/users/all"))
				.andExpect(jsonPath("$[?(@.email == 'elenco1@test.it')]").isEmpty());
	}

	// ---------------------------------- OPERAZIONI MULTIPLE --------------------------------

	private org.springframework.test.web.servlet.ResultActions invia(String indirizzo, String json) throws Exception {
		return mvc.perform(post(indirizzo).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private static org.springframework.test.web.servlet.ResultMatcher errore(String inizio) {
		return jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith(inizio));
	}

	@Test
	void rimuoviLibri_tuttiONessuno() throws Exception {
		String uno = creaLibro("Multipla uno");
		String due = creaLibro("Multipla due");
		users.createDtoin("Anna", "Rossi", "multipla@test.it");
		users.bookAssignment("multipla@test.it", "Multipla uno", uno);
		books.findBook("Multipla due", due);
		users.findUser("multipla@test.it");

		invia("/api/books/removeList", "[\"" + uno + "\",\"MANCA\"]").andExpect(status().isNotFound())
				.andExpect(errore("Libro non presente nel sistema con ISBN: MANCA"));
		invia("/api/books/removeList", "[\"" + uno + "\",null]").andExpect(status().isNotFound());
		assertEquals("multipla@test.it", books.findBook("Multipla uno", uno).getProprietario());

		// un ISBN ripetuto conta una volta sola
		invia("/api/books/removeList", "[\"" + uno + "\",\"" + due + "\",\"" + uno + "\"]").andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
						.string("Libri rimossi: 2"));
		assertThrows(BookNotFoundException.class, () -> books.findBook("Multipla due", due));
		assertEquals(0, users.findUser("multipla@test.it").getBooksInPossession().size());
	}

	@Test
	void creaUtenti_tuttiONessuno() throws Exception {
		String anna = "{\"name\":\" Anna \",\"surname\":\"D'Angi\u00f2\",\"email\":\"lista1@test.it\"}";
		String luca = "{\"name\":\"Luca\",\"surname\":\"Verdi\",\"email\":\"lista2@test.it\"}";
		String url = "/api/users/createList";

		invia(url, "[" + anna + "," + luca.replace("lista2@test.it", "pippo") + "]").andExpect(status().isBadRequest())
				.andExpect(errore("Utente n. 2 (\u00abpippo\u00bb): L'email non"));
		invia(url, "[" + anna + "," + luca.replace("Luca", " ") + "]").andExpect(status().isBadRequest())
				.andExpect(errore("Utente n. 2 (\u00ablista2@test.it\u00bb): Il nome"));
		invia(url, "[" + anna + ",{\"name\":\"Luca\",\"email\":\"lista2@test.it\"}]").andExpect(status().isBadRequest())
				.andExpect(errore("Utente n. 2 (\u00ablista2@test.it\u00bb): Il cognome"));
		invia(url, "[" + anna + "," + anna + "]").andExpect(status().isConflict())
				.andExpect(errore("Utente n. 2 (\u00ablista1@test.it\u00bb)"));
		invia(url, "[" + anna + ",null]").andExpect(status().isBadRequest()).andExpect(errore("Utente n. 2: dati"));
		assertEquals(false, userRep.existsByEmail("lista1@test.it"));

		invia(url, "[" + anna + "," + luca + "]").andExpect(status().isOk());
		assertEquals("Anna", users.findUser("lista1@test.it").getName());
		assertEquals("D'Angi\u00f2", users.findUser("lista1@test.it").getSurname());
	}

	@Test
	void rimuoviUtenti_liberaILibri() throws Exception {
		String isbn = creaLibro("Multipla utenti");
		users.createDtoin("Anna", "Rossi", "via1@test.it");
		users.createDtoin("Luca", "Verdi", "via2@test.it");
		users.bookAssignment("via1@test.it", "Multipla utenti", isbn);

		invia("/api/users/removeList", "[\"via1@test.it\",\"manca@test.it\"]").andExpect(status().isNotFound())
				.andExpect(errore("Utente non registrato con la email: manca@test.it"));
		assertEquals(1, users.findUser("via1@test.it").getBooksInPossession().size());

		invia("/api/users/removeList", "[\"via1@test.it\",\"via2@test.it\",\"via1@test.it\"]").andExpect(status().isOk());
		assertThrows(UserNotFoundException.class, () -> users.findUser("via1@test.it"));
		assertEquals("Non venduto", books.findBook("Multipla utenti", isbn).getProprietario());
	}

	@Test
	void creaListaLibri_segnalaUnLibroVuoto() throws Exception {
		invia("/api/books/createList/", "[null]").andExpect(status().isBadRequest()).andExpect(errore("Libro n. 1"));
	}

	@Test
	void email_deveAvereUnFormatoValido() throws Exception {
		for (String email : new String[] { "pippo", "a@b", "a b@test.it", "@test.it", "a@@test.it", "a@test..it", "a@test." }) {
			mvc.perform(post("/api/users/create").param("nome", "Anna").param("cognome", "Rossi").param("email", email))
					.andExpect(status().isBadRequest()).andExpect(errore("L'email non"));
		}
		for (String email : new String[] { "anna.rossi+libri@mail.test.it", "o'neil@test.it", " spazi@test.it " }) {
			mvc.perform(post("/api/users/create").param("nome", "Anna").param("cognome", "Rossi").param("email", email))
					.andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email.strip()));
		}
		mvc.perform(patch("/api/users/modify/json").param("email", "spazi@test.it")
				.contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"pippo\"}")).andExpect(status().isBadRequest());

		// un utente registrato prima del controllo si puo' ancora correggere ed eliminare
		userRep.save(User.builder().nome("Vecchio").cognome("Utente").email("eyy").build());
		mvc.perform(patch("/api/users/modify/json").param("email", "eyy").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Nuovo\",\"email\":\"eyy\"}")).andExpect(status().isOk());
		mvc.perform(delete("/api/users/delete").param("email", "eyy")).andExpect(status().isOk());
	}

	// --------------------------------------- RESET DATI ------------------------------------

	private org.springframework.test.web.servlet.ResultActions resetta(String email) throws Exception {
		return mvc.perform(patch("/api/users/reset").param("email", email));
	}

	@Test
	void reset_restituisceTuttiILibriEMantieneIDati() throws Exception {
		users.createDtoin("Bea", "Neri", "reset@test.it");
		users.createDtoin("Ugo", "Verdi", "altro.reset@test.it");
		// due libri possono avere lo stesso titolo
		String uno = creaLibro("Reset");
		String due = books.createDtoInParam("Reset", "Romanzo", "Altro autore", "Italiano", 10).getIdentificativoIsbn();
		String tre = creaLibro("Reset di un altro");
		users.bookAssignment("reset@test.it", "Reset", uno);
		users.bookAssignment("reset@test.it", "Reset", due);
		users.bookAssignment("altro.reset@test.it", "Reset di un altro", tre);
		// i dati in cache devono aggiornarsi
		books.findBook("Reset", uno);
		users.findUser("reset@test.it");

		// il secondo reset non trova libri, ma non e' un errore
		for (int i = 0; i < 2; i++) {
			resetta("reset@test.it").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Bea"))
					.andExpect(jsonPath("$.surname").value("Neri")).andExpect(jsonPath("$.email").value("reset@test.it"))
					.andExpect(jsonPath("$.booksInPossession.length()").value(0));
		}

		assertEquals(0, users.findUser("reset@test.it").getBooksInPossession().size());
		assertEquals("Non venduto", books.findBook("Reset", uno).getProprietario());
		assertEquals("Non venduto", books.findBook("Reset", due).getProprietario());
		assertEquals("altro.reset@test.it", books.findBook("Reset di un altro", tre).getProprietario());

		resetta("manca@test.it").andExpect(status().isNotFound());
		resetta(" ").andExpect(status().isBadRequest());
	}

	// ---------------------------------------- STORICO --------------------------------------

	/** Descrizioni delle modifiche di un utente, dalla meno recente. */
	private List<String> storico(String email) {
		return users.findHistory(email, 0, 100).stream().map(StoricoDto::getDescrizione).toList().reversed();
	}

	@Test
	void storico_registraTutteLeModifiche() {
		creaUtenti("storia@test.it", "amico@test.it");
		String uno = creaLibro("Storia uno");
		String due = creaLibro("Storia due");

		// il cognome resta uguale, quindi non e' una modifica
		users.modifyUserJson("storia@test.it", new UserDtoIn("Sara", "Rossi", "sara@test.it"));
		users.modifyUserParams(null, "Neri", "sara@test.it");
		users.bookAssignment("sara@test.it", "Storia uno", uno);
		users.transferBook("sara@test.it", "amico@test.it", uno);
		users.transferBook("amico@test.it", "sara@test.it", uno);
		users.removeBook("sara@test.it", "Storia uno");
		users.bookAssignment("sara@test.it", "Storia uno", uno);
		books.deleteBook(uno);
		users.bookAssignment("sara@test.it", "Storia due", due);
		users.resetUser("sara@test.it");
		users.resetUser("sara@test.it");
		// chi cambia email si vede con quella attuale
		users.modifyUserJson("amico@test.it", UserDtoIn.builder().email("amica@test.it").build());

		assertEquals(List.of("Utente registrato",
				"Nome modificato da \u00abAnna\u00bb a \u00abSara\u00bb",
				"Email modificata da \u00abstoria@test.it\u00bb a \u00absara@test.it\u00bb",
				"Cognome modificato da \u00abRossi\u00bb a \u00abNeri\u00bb",
				"Ha preso \u00abStoria uno\u00bb",
				"Ha passato \u00abStoria uno\u00bb a amica@test.it",
				"Ha ricevuto \u00abStoria uno\u00bb da amica@test.it",
				"Ha restituito \u00abStoria uno\u00bb",
				"Ha preso \u00abStoria uno\u00bb",
				"Non ha pi\u00f9 \u00abStoria uno\u00bb: il libro \u00e8 stato eliminato",
				"Ha preso \u00abStoria due\u00bb",
				"Ha restituito \u00abStoria due\u00bb",
				"Reset: restituiti tutti i libri"), storico("sara@test.it"));
		assertEquals(4, storico("amica@test.it").size());
	}

	@Test
	void storico_nonRegistraLeOperazioniFallite() throws Exception {
		creaUtenti("fallita1@test.it", "fallita2@test.it");
		String isbn = creaLibro("Fallita");
		users.bookAssignment("fallita1@test.it", "Fallita", isbn);
		long prima = historyRep.count();

		assertThrows(BookAlreadyAssignedException.class,
				() -> users.bookAssignment("fallita2@test.it", "Fallita", isbn));
		passa("fallita2@test.it", "fallita1@test.it", isbn).andExpect(status().isConflict());
		invia("/api/books/removeList", "[\"" + isbn + "\",\"MANCA\"]").andExpect(status().isNotFound());
		invia("/api/users/createList", "[{\"name\":\"Anna\",\"surname\":\"Rossi\",\"email\":\"fallita3@test.it\"},"
				+ "{\"name\":\"Anna\",\"surname\":\"Rossi\",\"email\":\"pippo\"}]").andExpect(status().isBadRequest());

		assertEquals(prima, historyRep.count());
	}

	@Test
	void storico_siEliminaConLUtente() {
		creaUtenti("resta@test.it", "parte@test.it");
		String isbn = creaLibro("Addio");
		users.bookAssignment("resta@test.it", "Addio", isbn);
		users.transferBook("resta@test.it", "parte@test.it", isbn);
		long prima = historyRep.count();

		users.removeUser("parte@test.it");

		// spariscono le sue due voci, e la sua email da quelle degli altri
		assertEquals(prima - 2, historyRep.count());
		assertEquals("Ha passato \u00abAddio\u00bb a un utente eliminato", storico("resta@test.it").getLast());
		creaUtenti("parte@test.it");
		assertEquals(List.of("Utente registrato"), storico("parte@test.it"));
	}

	@Test
	void storico_dallaPiuRecenteEAPagine() throws Exception {
		creaUtenti("pagine@test.it");
		for (String nome : new String[] { "Bea", "Carla", "Dora" }) {
			users.modifyUserParams(nome, null, "pagine@test.it");
		}

		mvc.perform(get("/api/users/history").param("email", "pagine@test.it").param("size", "2"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.content[*].nuovoValore").value(soloQuesti("Dora", "Carla")))
				.andExpect(jsonPath("$.content[0].azione").value("NOME_MODIFICATO"))
				.andExpect(jsonPath("$.content[0].vecchioValore").value("Carla"))
				.andExpect(jsonPath("$.content[0].libro").doesNotExist())
				.andExpect(jsonPath("$.page.totalElements").value(4));
		String data = users.findHistory("pagine@test.it", 0, 1).getContent().get(0).getData().toString();
		mvc.perform(get("/api/users/history").param("email", "pagine@test.it"))
				.andExpect(jsonPath("$.content[0].data").value(org.hamcrest.Matchers.startsWith(data.substring(0, 16))));

		mvc.perform(get("/api/users/history").param("email", "manca@test.it")).andExpect(status().isNotFound());
		for (String[] errato : new String[][] { { "size", "0" }, { "size", "101" }, { "page", "-1" } }) {
			mvc.perform(get("/api/users/history").param("email", "pagine@test.it").param(errato[0], errato[1]))
					.andExpect(status().isBadRequest());
		}
	}

	// ----------------------------------- CONTROLLO ACQUISTO --------------------------------

	private org.springframework.test.web.servlet.ResultActions passa(String da, String a, String isbn) throws Exception {
		return mvc.perform(patch("/api/users/transfer").param("daEmail", da).param("aEmail", a).param("codiceISBN", isbn));
	}

	private void creaUtenti(String... emails) {
		for (String email : emails) {
			users.createDtoin("Anna", "Rossi", email);
		}
	}

	/** Avvia le azioni nello stesso momento e restituisce gli errori di quelle rifiutate. */
	private static List<Throwable> insieme(List<Callable<?>> azioni) throws Exception {
		CyclicBarrier via = new CyclicBarrier(azioni.size());
		List<Throwable> errori = new ArrayList<>();
		try (ExecutorService pool = Executors.newFixedThreadPool(azioni.size())) {
			List<Future<?>> esiti = new ArrayList<>();
			for (Callable<?> azione : azioni) {
				esiti.add(pool.submit(() -> {
					via.await();
					return azione.call();
				}));
			}
			for (Future<?> esito : esiti) {
				try {
					esito.get();
				} catch (ExecutionException e) {
					errori.add(e.getCause());
				}
			}
		}
		return errori;
	}

	private static void tuttiDiTipo(Class<? extends Throwable> tipo, List<Throwable> errori) {
		errori.forEach(e -> assertEquals(tipo, e.getClass()));
	}

	@Test
	void passaggio_cambiaIlProprietario() throws Exception {
		String isbn = creaLibro("Passaggio");
		creaUtenti("da@test.it", "a@passaggio.it");
		users.bookAssignment("da@test.it", "Passaggio", isbn);
		// i dati in cache devono aggiornarsi
		books.findBook("Passaggio", isbn);
		users.findUser("da@test.it");
		users.findUser("a@passaggio.it");

		passa("da@test.it", "a@passaggio.it", isbn).andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("a@passaggio.it"))
				.andExpect(jsonPath("$.booksInPossession.length()").value(1))
				.andExpect(jsonPath("$.booksInPossession[0].proprietario").value("a@passaggio.it"));

		assertEquals("a@passaggio.it", books.findBook("Passaggio", isbn).getProprietario());
		assertEquals(0, users.findUser("da@test.it").getBooksInPossession().size());
		assertEquals(1, users.findUser("a@passaggio.it").getBooksInPossession().size());

		// chi lo ha ceduto non puo' piu' passarlo ne' restituirlo
		passa("da@test.it", "a@passaggio.it", isbn).andExpect(status().isConflict());
		assertThrows(BookNotInPossessionException.class, () -> users.removeBook("da@test.it", "Passaggio"));
		users.removeBook("a@passaggio.it", "Passaggio");
		assertEquals("Non venduto", books.findBook("Passaggio", isbn).getProprietario());
	}

	@Test
	void passaggio_rifiutaLeRichiesteNonValide() throws Exception {
		String isbn = creaLibro("Passaggio errori");
		creaUtenti("p1@test.it", "p2@test.it", "pieno@test.it");

		// nessuno possiede ancora il libro
		passa("p1@test.it", "p2@test.it", isbn).andExpect(status().isConflict())
				.andExpect(errore("Il libro \u00abPassaggio errori\u00bb non \u00e8 in possesso di p1@test.it"));

		users.bookAssignment("p1@test.it", "Passaggio errori", isbn);
		passa("p2@test.it", "pieno@test.it", isbn).andExpect(status().isConflict());
		passa("p1@test.it", "p1@test.it", isbn).andExpect(status().isBadRequest())
				.andExpect(errore("Il libro va passato a un utente diverso"));
		passa("p1@test.it", "manca@test.it", isbn).andExpect(status().isNotFound());
		passa("manca@test.it", "p2@test.it", isbn).andExpect(status().isNotFound());
		passa("p1@test.it", "p2@test.it", "MANCA").andExpect(status().isNotFound());
		passa("p1@test.it", " ", isbn).andExpect(status().isBadRequest());

		for (int i = 0; i < 5; i++) {
			users.bookAssignment("pieno@test.it", "Passaggio pieno " + i, creaLibro("Passaggio pieno " + i));
		}
		passa("p1@test.it", "pieno@test.it", isbn).andExpect(status().isConflict())
				.andExpect(errore("Un utente non pu\u00f2 avere pi\u00f9 di 5 libri"));

		assertEquals("p1@test.it", books.findBook("Passaggio errori", isbn).getProprietario());
	}

	@Test
	void richiesteInsieme_unLibroHaUnSoloProprietario() throws Exception {
		creaUtenti("i0@test.it", "i1@test.it", "i2@test.it", "i3@test.it");
		for (int giro = 0; giro < 10; giro++) {
			String titolo = "Insieme " + giro;
			String isbn = creaLibro(titolo);

			List<Callable<?>> acquisti = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				String email = "i" + i + "@test.it";
				acquisti.add(() -> users.bookAssignment(email, titolo, isbn));
			}
			List<Throwable> rifiutati = insieme(acquisti);
			assertEquals(3, rifiutati.size());
			tuttiDiTipo(BookAlreadyAssignedException.class, rifiutati);

			// il proprietario lo passa a due utenti e lo restituisce, tutto insieme: riesce una cosa sola
			String chi = books.findBook(titolo, isbn).getProprietario();
			List<Callable<?>> azioni = new ArrayList<>();
			for (int i = 0; i < 4 && azioni.size() < 2; i++) {
				String email = "i" + i + "@test.it";
				if (!email.equals(chi)) {
					azioni.add(() -> users.transferBook(chi, email, isbn));
				}
			}
			azioni.add(() -> users.removeBook(chi, titolo));
			rifiutati = insieme(azioni);
			assertEquals(2, rifiutati.size());
			tuttiDiTipo(BookNotInPossessionException.class, rifiutati);

			books.deleteBook(isbn);
		}
	}

	@Test
	void richiesteInsieme_nonSuperanoIlLimiteDiLibri() throws Exception {
		creaUtenti("cede@test.it");
		for (int giro = 0; giro < 10; giro++) {
			String email = "limite" + giro + "@test.it";
			creaUtenti(email);
			List<Callable<?>> azioni = new ArrayList<>();
			for (int i = 0; i < 7; i++) {
				String titolo = "Limite " + giro + " " + i;
				String isbn = creaLibro(titolo);
				if (i < 4) {
					users.bookAssignment(email, titolo, isbn);
				} else if (i < 6) {
					azioni.add(() -> users.bookAssignment(email, titolo, isbn));
				} else {
					users.bookAssignment("cede@test.it", titolo, isbn);
					azioni.add(() -> users.transferBook("cede@test.it", email, isbn));
				}
			}
			List<Throwable> rifiutati = insieme(azioni);

			assertEquals(5, users.findUser(email).getBooksInPossession().size());
			assertEquals(2, rifiutati.size());
			tuttiDiTipo(MaxBooksException.class, rifiutati);
			users.removeUser(email);
			users.removeUser("cede@test.it");
			creaUtenti("cede@test.it");
		}
	}

	@Test
	void modificaDelLibro_nonAnnullaUnPassaggioContemporaneo() throws Exception {
		String isbn = creaLibro("Passaggio e prezzo");
		creaUtenti("prezzo1@test.it", "prezzo2@test.it");
		users.bookAssignment("prezzo1@test.it", "Passaggio e prezzo", isbn);

		// il libro viene letto, passa di mano, e solo dopo si salva il nuovo prezzo
		tx.executeWithoutResult(stato -> {
			Book letto = bookRep.findByIdentificativoIsbn(isbn);
			try {
				assertEquals(List.of(), insieme(List.of(() -> users.transferBook("prezzo1@test.it", "prezzo2@test.it", isbn))));
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
			letto.setCosto(42);
		});

		Book salvato = bookRep.findByIdentificativoIsbn(isbn);
		assertEquals(42, salvato.getCosto());
		assertEquals("prezzo2@test.it", salvato.getProprietario().getEmail());
	}

	// ---------------------------------- CARATTERI SPECIALI ---------------------------------

	private String lista(String titolo) throws Exception {
		LibroDtoIn libro = new LibroDtoIn(null, titolo, "Speciale", "J.K. Rowling", "Italiano", 18.9);
		return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(java.util.List.of(libro));
	}

	@Test
	void titoliConCaratteriSpeciali_funzionanoInOgniOperazione() throws Exception {
		users.createDtoin("Anna", "Rossi", "speciali@test.it");
		String[] titoli = { "Harry Potter e l'Ordine della Fenice", "L\u2019isola di Arturo", "\u00c8 stato cos\u00ec",
				"It", "1/2 di vita", "\"Virgolette\" e \\ barra", "C# & C++: 100%?", "<b>Tag</b>", "../salita", "???",
				"\ud83d\udc09 Il drago", "\u6d77\u8fba\u306e\u30ab\u30d5\u30ab" };

		for (String titolo : titoli) {
			mvc.perform(post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON).content(lista(titolo)))
					.andExpect(status().isOk());
			String isbn = bookRep.findAll().stream().filter(b -> b.getTitolo().equals(titolo)).findFirst()
					.orElseThrow(() -> new AssertionError("Non salvato: " + titolo)).getIdentificativoIsbn();

			mvc.perform(get("/api/books/find").param("title", titolo).param("isbnId", isbn))
					.andExpect(status().isOk()).andExpect(jsonPath("$.titolo").value(titolo));
			mvc.perform(get("/api/books/search").param("title", titolo).param("type", "speciale"))
					.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti(titolo)));
			mvc.perform(patch("/api/users/buy").param("email", "speciali@test.it").param("bookName", titolo)
					.param("codiceISBN", isbn)).andExpect(status().isOk());
			mvc.perform(patch("/api/users/remove").param("email", "speciali@test.it").param("nomeLibro", titolo))
					.andExpect(status().isOk());
			// l'ISBN generato si puo' usare in un indirizzo
			org.junit.jupiter.api.Assertions.assertTrue(isbn.matches("[\\p{L}\\p{N}]+-[\\p{L}\\p{N}]+-[0-9A-F]{8}"), isbn);
			mvc.perform(patch("/api/books/modify/{isbn}", isbn).contentType(MediaType.APPLICATION_JSON)
					.content("{\"costo\":5}")).andExpect(status().isOk());
			mvc.perform(delete("/api/books/remove").param("isbnId", isbn)).andExpect(status().isOk());
		}
	}

	@Test
	void apostrofoTipografico_siTrovaConQuelloSemplice() throws Exception {
		creaLibro("L\u2019apostrofo curvo");
		creaLibro("L'apostrofo dritto");

		for (String cercato : new String[] { "l'apostrofo", "l\u2019apostrofo" }) {
			mvc.perform(get("/api/books/search").param("text", cercato))
					.andExpect(jsonPath("$.page.totalElements").value(2));
		}
	}

	@Test
	void spaziAiBordi_vengonoTolti() {
		String isbn = creaLibro("  Bordi  ");

		assertEquals("Bordi", books.findBook("Bordi", isbn).getTitolo());
		assertEquals("Bordi due", books.modifyBookParam(isbn, " Bordi due ", null, null, null, null).getTitolo());
		assertThrows(com.library.model.exception.TitleException.class, () -> creaLibro("   "));
	}

	@Test
	void creaLista_lErroreIndicaIlLibroDaCorreggere() throws Exception {
		String valido = "{\"titolo\":\"Errore uno\",\"tipologia\":\"Romanzo\",\"autore\":\"Autore\",\"linguaggio\":\"Italiano\",\"costo\":9}";

		mvc.perform(post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON)
				.content("[" + valido + "," + valido.replace("uno", "due").replace("Autore", "Io") + "]"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail")
						.value(org.hamcrest.Matchers.startsWith("Libro n. 2 (\u00abErrore due\u00bb): Autore")));
		mvc.perform(post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON)
				.content("[" + valido + "," + valido + "]"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
						.value(org.hamcrest.Matchers.startsWith("Libro n. 2 (\u00abErrore uno\u00bb)")));
	}

	@Test
	void jsonNonValido_lErroreIndicaIlPunto() throws Exception {
		String[][] casi = {
				{ "[\n{\"titolo\":\"Uno\"},\n]", "JSON non valido alla riga 3" }, // virgola finale
				{ "[\n{\"titolo\":\"l\\'Ordine\"}]", "JSON non valido alla riga 2" }, // apostrofo con la barra
				{ "{\"titolo\":\"Uno\"}", "Valore non adatto alla riga 1" }, // manca l'elenco
				{ "[{\"costo\":\"dieci\"}]", "Valore non adatto alla riga 1" },
				{ "", "Il corpo della richiesta manca" } };
		for (String[] caso : casi) {
			mvc.perform(post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON).content(caso[0]))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith(caso[1])));
		}
		mvc.perform(post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON)
				.content("[{\"titolo\":\"Perch\u00e9 no\"}]".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("UTF-8")));
	}

	// --------------------------------------- RICERCA ---------------------------------------

	private static org.hamcrest.Matcher<Iterable<? extends String>> soloQuesti(String... valori) {
		return org.hamcrest.Matchers.contains(valori);
	}

	@Test
	void ricercaLibri_combinaIFiltri() throws Exception {
		String isbn = books.createDtoInParam("Ricerca A 100% rossa", "Giallo", "Zorzi", "Italiano", 5).getIdentificativoIsbn();
		books.createDtoInParam("Ricerca B 100 verde", "Giallo", "Zorzi", "Inglese", 15);
		books.createDtoInParam("Ricerca C blu", "Saggio", "Zorzini", "Italiano", 25);
		users.createDtoin("Anna", "Rossi", "ricerca@test.it");
		users.bookAssignment("ricerca@test.it", "Ricerca A 100% rossa", isbn);

		// senza distinguere maiuscole e minuscole, ordinati per titolo
		mvc.perform(get("/api/books/search").param("author", "ZORZI")).andExpect(status().isOk())
				.andExpect(jsonPath("$.content[*].titolo")
						.value(soloQuesti("Ricerca A 100% rossa", "Ricerca B 100 verde", "Ricerca C blu")))
				.andExpect(jsonPath("$.page.totalElements").value(3));
		mvc.perform(get("/api/books/search").param("author", "zorzi").param("type", "giallo").param("language", "ingl"))
				.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti("Ricerca B 100 verde")));
		// i limiti di prezzo sono inclusi
		mvc.perform(get("/api/books/search").param("author", "zorzi").param("minPrice", "15").param("maxPrice", "25"))
				.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti("Ricerca B 100 verde", "Ricerca C blu")));
		mvc.perform(get("/api/books/search").param("author", "zorzi").param("available", "false"))
				.andExpect(jsonPath("$.content[*].proprietario").value(soloQuesti("ricerca@test.it")));
		mvc.perform(get("/api/books/search").param("author", "zorzi").param("available", "true"))
				.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti("Ricerca B 100 verde", "Ricerca C blu")));
		// % e' un carattere come gli altri
		mvc.perform(get("/api/books/search").param("title", "100%"))
				.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti("Ricerca A 100% rossa")));
		// la ricerca libera guarda anche l'ISBN; i filtri vuoti non contano
		mvc.perform(get("/api/books/search").param("text", isbn).param("title", "").param("minPrice", ""))
				.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti("Ricerca A 100% rossa")));
		mvc.perform(get("/api/books/search").param("text", "non esiste")).andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.page.totalElements").value(0));
	}

	@Test
	void ricercaLibri_paginaEOrdina() throws Exception {
		for (int i = 1; i <= 5; i++) {
			books.createDtoInParam("Pagina " + i, "Romanzo", "Paginatore", "Italiano", 10);
		}

		// con lo stesso prezzo nessun libro si ripete o manca tra una pagina e l'altra
		String[][] attesi = { { "Pagina 1", "Pagina 2" }, { "Pagina 3", "Pagina 4" }, { "Pagina 5" } };
		for (int i = 0; i < attesi.length; i++) {
			mvc.perform(get("/api/books/search").param("author", "paginatore").param("sort", "costo,desc")
					.param("size", "2").param("page", "" + i))
					.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti(attesi[i])))
					.andExpect(jsonPath("$.page.totalPages").value(3));
		}
		mvc.perform(get("/api/books/search").param("author", "paginatore").param("sort", "titolo,desc").param("size", "1"))
				.andExpect(jsonPath("$.content[*].titolo").value(soloQuesti("Pagina 5")));

		mvc.perform(get("/api/books/search").param("size", "5000")).andExpect(jsonPath("$.page.size").value(100));
		mvc.perform(get("/api/books/search").param("sort", "proprietario")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("titolo")));
		mvc.perform(get("/api/books/search").param("minPrice", "abc")).andExpect(status().isBadRequest());
	}

	@Test
	void ricercaUtenti_filtraEPagina() throws Exception {
		users.createDtoin("Anna", "Cercati", "zeta@cerca.it");
		users.createDtoin("Bruno", "Cercati", "beta@cerca.it");
		users.createDtoin("Carla", "Altri", "carla@cerca.it");
		for (String titolo : new String[] { "Cercati uno", "Cercati due" }) {
			users.bookAssignment("zeta@cerca.it", titolo, creaLibro(titolo));
		}

		// un utente con due libri conta una volta sola
		mvc.perform(get("/api/users/search").param("text", "@cerca.it").param("size", "2")).andExpect(status().isOk())
				.andExpect(jsonPath("$.content[*].name").value(soloQuesti("Carla", "Anna")))
				.andExpect(jsonPath("$.content[1].booksInPossession.length()").value(2))
				.andExpect(jsonPath("$.page.totalElements").value(3))
				.andExpect(jsonPath("$.page.totalPages").value(2));
		mvc.perform(get("/api/users/search").param("text", "anna cerc"))
				.andExpect(jsonPath("$.content[*].email").value(soloQuesti("zeta@cerca.it")));
		mvc.perform(get("/api/users/search").param("cognome", "cercati").param("sort", "email"))
				.andExpect(jsonPath("$.content[*].name").value(soloQuesti("Bruno", "Anna")));
		mvc.perform(get("/api/users/search").param("sort", "booksInPossession")).andExpect(status().isBadRequest());
	}

	// --------------------------------------- EXPORT CSV ------------------------------------

	/** Scarica il CSV, controlla formato e intestazioni e ne restituisce il testo senza il segno iniziale. */
	private String esporta(String indirizzo, String file, String... parametri) throws Exception {
		org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder richiesta = get(indirizzo);
		for (int i = 0; i < parametri.length; i += 2) {
			richiesta.param(parametri[i], parametri[i + 1]);
		}
		byte[] corpo = mvc.perform(richiesta).andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
				.andExpect(header().string("Content-Disposition", "attachment; filename=\"" + file + "\""))
				.andReturn().getResponse().getContentAsByteArray();
		String testo = new String(corpo, java.nio.charset.StandardCharsets.UTF_8);
		assertEquals('\uFEFF', testo.charAt(0));
		return testo.substring(1);
	}

	@Test
	void exportLibri_rispettaFiltriOrdineECaratteriSpeciali() throws Exception {
		String titoli = "Titolo;Autore;Tipologia;Lingua;Prezzo;ISBN;Proprietario\r\n";
		String a = books.createDtoInParam("Perch\u00e9 l'\"isola\"; e poi", "Saggio", "Esportati", "Italiano", 1234.5)
				.getIdentificativoIsbn();
		String b = books.createDtoInParam("=1+1", "Saggio", "Esportati", "Italiano", 7).getIdentificativoIsbn();
		creaUtenti("+csv@test.it");
		users.bookAssignment("+csv@test.it", "=1+1", b);

		assertEquals(titoli
				+ "\"Perch\u00e9 l'\"\"isola\"\"; e poi\";Esportati;Saggio;Italiano;1234,50;" + a + ";Non venduto\r\n"
				+ "'=1+1;Esportati;Saggio;Italiano;7,00;" + b + ";'+csv@test.it\r\n",
				esporta("/api/books/export", "libri.csv", "author", "esportati", "sort", "costo,desc"));
		assertEquals(titoli, esporta("/api/books/export", "libri.csv", "text", "non esiste"));
	}

	@Test
	void exportLibri_comprendeTutteLePagine() throws Exception {
		for (int i = 0; i < 105; i++) {
			books.createDtoInParam("Tanti " + i, "Romanzo", "Centocinque", "Italiano", 10);
		}
		// le pagine della ricerca si fermano a 100 elementi
		assertEquals(106, esporta("/api/books/export", "libri.csv", "author", "centocinque").lines().count());
	}

	@Test
	void exportUtenti_elencaILibriInPossesso() throws Exception {
		users.createDtoin("Zoe", "Csv", "zoe@esporta.it");
		users.createDtoin("Ugo", "Csv", "ugo@esporta.it");
		for (String titolo : new String[] { "Esporta uno", "Esporta, due" }) {
			users.bookAssignment("zoe@esporta.it", titolo, creaLibro(titolo));
		}

		assertEquals("Nome;Cognome;Email;Numero libri;Libri\r\n"
				+ "Ugo;Csv;ugo@esporta.it;0;\r\n"
				+ "Zoe;Csv;zoe@esporta.it;2;Esporta uno | Esporta, due\r\n",
				esporta("/api/users/export", "utenti.csv", "text", "@esporta.it"));
	}

	@Test
	void export_segnalaGliErrori() throws Exception {
		for (String indirizzo : new String[] { "/api/books/export", "/api/users/export" }) {
			mvc.perform(get(indirizzo).param("sort", "password").accept("text/csv")).andExpect(status().isBadRequest())
					.andExpect(errore("Non si pu\u00f2 ordinare per: password"));
		}
	}

	// ---------------------------------------- LINGUA ---------------------------------------

	/** Risposta alla richiesta con l'intestazione Accept-Language indicata. */
	private String risposta(String lingua, MockHttpServletRequestBuilder richiesta) throws Exception {
		return mvc.perform(richiesta.header("Accept-Language", lingua)).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
	}

	/** Controlla l'errore senza indicare la lingua, poi in inglese. */
	private void erroreTradotto(Supplier<MockHttpServletRequestBuilder> richiesta, String italiano, String inglese)
			throws Exception {
		mvc.perform(richiesta.get()).andExpect(jsonPath("$.detail").value(italiano));
		mvc.perform(richiesta.get().header("Accept-Language", "en")).andExpect(jsonPath("$.detail").value(inglese));
	}

	@Test
	void lingua_sceltaDallaRichiesta() throws Exception {
		String[][] casi = { { "it", "Libro non trovato" }, { "it-CH", "Libro non trovato" }, { "en", "Book not found" },
				{ "en-US,en;q=0.9", "Book not found" }, { "fr-FR,en;q=0.5", "Book not found" },
				{ "fr", "Libro non trovato" } };
		for (String[] caso : casi) {
			mvc.perform(get("/api/books/find").param("title", "Manca").param("isbnId", "X")
					.header("Accept-Language", caso[0])).andExpect(status().isNotFound()).andExpect(errore(caso[1]));
		}
	}

	@Test
	void lingua_traduceLeConferme() throws Exception {
		assertEquals("Users registered: 1", risposta("en", post("/api/users/createList")
				.contentType(MediaType.APPLICATION_JSON)
				.content("[{\"name\":\"Anna\",\"surname\":\"Rossi\",\"email\":\"conferma@test.it\"}]")));
		assertEquals("User with email: conferma@test.it removed",
				risposta("en", delete("/api/users/delete").param("email", "conferma@test.it")));

		String isbn = creaLibro("Conferma");
		assertEquals("Book with ISBN: " + isbn + ", successfully removed.",
				risposta("en", delete("/api/books/remove").param("isbnId", isbn)));
		creaLibro("Conferma");
		assertEquals("Libro con ISBN: " + isbn + ", rimosso con successo.",
				risposta("it", delete("/api/books/remove").param("isbnId", isbn)));
	}

	@Test
	void lingua_traduceGliErrori() throws Exception {
		erroreTradotto(() -> post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON)
				.content("[{\"titolo\":\"Uno\",\"tipologia\":\"Romanzo\",\"autore\":\"Autore\",\"linguaggio\":\"Italiano\"}]"),
				"Libro n. 1 (\u00abUno\u00bb): Il prezzo non \u00e8 valido, deve essere maggiore di 0",
				"Book no. 1 (\"Uno\"): The price is not valid, it must be greater than 0");
		erroreTradotto(() -> post("/api/users/create").param("nome", "Anna").param("cognome", "Rossi")
				.param("email", "pippo"),
				"L'email non \u00e8 valida, deve essere del tipo nome@dominio.it",
				"The email is not valid, it must look like name@domain.com");
		erroreTradotto(() -> post("/api/books/createList/").contentType(MediaType.APPLICATION_JSON).content("[\n,]"),
				"JSON non valido alla riga 2, colonna 1: controlla virgole, virgolette e barre rovesciate (\\) vicino a "
						+ "quel punto. L'apostrofo si scrive cos\u00ec com'\u00e8, senza barra davanti",
				"Invalid JSON at line 2, column 1: check commas, quotes and backslashes (\\) near that point. "
						+ "An apostrophe is written as it is, with no backslash before it");
		erroreTradotto(() -> get("/api/users/search").param("sort", "password"),
				"Non si pu\u00f2 ordinare per: password. Campi ammessi: cognome, email, nome",
				"Cannot sort by: password. Allowed fields: cognome, email, nome");
	}

	@Test
	void lingua_traduceGliErroriDiSpring() throws Exception {
		erroreTradotto(() -> get("/api/books/find").param("title", "Uno"),
				"Manca il parametro \u00abisbnId\u00bb", "The parameter \"isbnId\" is missing");
		erroreTradotto(() -> patch("/api/books/modify/param").param("isbnId", "X").param("price", "dieci"),
				"Il valore \u00abdieci\u00bb non \u00e8 adatto al parametro \u00abprice\u00bb",
				"The value \"dieci\" is not suitable for the parameter \"price\"");
		erroreTradotto(() -> get("/api/users/find").param("email", " "),
				"Un parametro \u00e8 vuoto o fuori dai limiti consentiti",
				"A parameter is empty or outside the allowed limits");
		erroreTradotto(() -> get("/api/books/search").param("minPrice", "dieci"),
				"Un dato inviato \u00e8 vuoto o non valido", "A submitted value is empty or not valid");
		erroreTradotto(() -> post("/api/books/all"),
				"Il metodo POST non \u00e8 ammesso per questo indirizzo", "The method POST is not allowed for this address");
		erroreTradotto(() -> post("/api/users/createList").contentType(MediaType.TEXT_PLAIN).content("x"),
				"Il formato \u00abtext/plain;charset=UTF-8\u00bb non \u00e8 ammesso",
				"The format \"text/plain;charset=UTF-8\" is not allowed");
		erroreTradotto(() -> get("/api/books/export").accept(MediaType.APPLICATION_JSON),
				"Il formato richiesto non \u00e8 disponibile, quelli ammessi sono: [text/csv;charset=UTF-8]",
				"The requested format is not available, the allowed ones are: [text/csv;charset=UTF-8]");
		erroreTradotto(() -> get("/api/manca"), "Indirizzo inesistente", "Address not found");
	}

	@Test
	void lingua_nonSiMescolaNellaCache() throws Exception {
		String isbn = creaLibro("Cache lingua");
		// dalla terza richiesta in poi la risposta arriva dalla cache
		for (String[] caso : new String[][] { { "it", "Non venduto" }, { "en", "Not sold" }, { "it", "Non venduto" },
				{ "en-GB", "Not sold" } }) {
			mvc.perform(get("/api/books/find").param("title", "Cache lingua").param("isbnId", isbn)
					.header("Accept-Language", caso[0])).andExpect(jsonPath("$.proprietario").value(caso[1]));
		}
	}

	@Test
	void lingua_traduceStoricoECsv() throws Exception {
		creaUtenti("inglese@test.it", "altra@test.it");
		String titolo = "L'isola {0}"; // apostrofo e graffe non devono confondersi con quelli delle frasi
		String isbn = creaLibro(titolo);
		users.modifyUserParams("Sara", null, "inglese@test.it");
		users.bookAssignment("inglese@test.it", titolo, isbn);
		users.transferBook("inglese@test.it", "altra@test.it", isbn);
		users.removeUser("altra@test.it");

		mvc.perform(get("/api/users/history").param("email", "inglese@test.it").header("Accept-Language", "en"))
				.andExpect(jsonPath("$.content[*].descrizione").value(soloQuesti(
						"Passed \"L'isola {0}\" to a deleted user", "Took \"L'isola {0}\"",
						"First name changed from \"Anna\" to \"Sara\"", "User registered")))
				// i nomi delle azioni servono ai programmi e non cambiano
				.andExpect(jsonPath("$.content[3].azione").value("REGISTRAZIONE"));

		assertEquals("\uFEFFTitle;Author;Genre;Language;Price;ISBN;Owner\r\n"
				+ "L'isola {0};Autore;Romanzo;Italiano;10,00;" + isbn + ";Not sold\r\n",
				risposta("en", get("/api/books/export").param("title", titolo)));
		assertEquals("\uFEFFFirst name;Last name;Email;Number of books;Books\r\nSara;Rossi;inglese@test.it;0;\r\n",
				risposta("en", get("/api/users/export").param("email", "inglese@test.it")));
	}

	@Test
	void lingua_iDueFileHannoLeStesseVoci() throws Exception {
		Properties italiano = PropertiesLoaderUtils.loadProperties(new ClassPathResource("messages.properties"));
		Properties inglese = PropertiesLoaderUtils.loadProperties(new ClassPathResource("messages_en.properties"));
		assertEquals(new TreeSet<>(italiano.stringPropertyNames()), new TreeSet<>(inglese.stringPropertyNames()));

		for (String voce : italiano.stringPropertyNames()) {
			assertEquals(segnaposti(italiano.getProperty(voce)), segnaposti(inglese.getProperty(voce)), voce);
			for (Properties testi : List.of(italiano, inglese)) {
				// un apostrofo singolo sparirebbe dalla risposta
				assertEquals(-1, testi.getProperty(voce).replace("''", "").indexOf('\''), voce);
			}
		}
		for (AzioneUtente azione : AzioneUtente.values()) {
			assertNotNull(italiano.getProperty("storico." + azione), "Manca la frase di " + azione);
		}
	}

	private static Set<String> segnaposti(String testo) {
		return Pattern.compile("\\{\\d}").matcher(testo).results().map(MatchResult::group).collect(Collectors.toSet());
	}

	@Test
	void healthCheck_rispondeSenzaEsporreAltriDati() throws Exception {
		mvc.perform(get("/actuator/health")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP")).andExpect(jsonPath("$.components").doesNotExist());
		mvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
	}

	@Test
	void frontend_eServitoDaSpring() throws Exception {
		mvc.perform(get("/index.html")).andExpect(status().isOk());
		mvc.perform(get("/app.js")).andExpect(status().isOk());
	}

}

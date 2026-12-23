package com.library;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.library.model.repo.BookRepository;
import com.library.model.repo.UserRepository;
import com.library.model.service.BookServ;
import com.library.model.service.UserServ;

/**
 * Test delle statistiche, su un database H2 in memoria svuotato prima di ogni test.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:statistiche")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class StatsIntegrationTest {

	@Autowired
	private BookServ books;
	@Autowired
	private UserServ users;
	@Autowired
	private BookRepository bookRep;
	@Autowired
	private UserRepository userRep;
	@Autowired
	private MockMvc mvc;

	@BeforeEach
	void svuota() {
		bookRep.deleteAll();
		userRep.deleteAll();
	}

	@Test
	void senzaDati_restituisceZeroEdElenchiVuoti() throws Exception {
		mvc.perform(get("/api/stats")).andExpect(status().isOk())
				.andExpect(jsonPath("$.libri.totale").value(0))
				.andExpect(jsonPath("$.libri.prezzoMedio").value(0.0))
				.andExpect(jsonPath("$.libri.valoreTotale").value(0.0))
				.andExpect(jsonPath("$.libri.perAutore").isEmpty())
				.andExpect(jsonPath("$.utenti.totale").value(0));
	}

	@Test
	void calcolaTotaliPrezziEClassifiche() throws Exception {
		String uno = books.createDtoInParam("Libro uno", "Romanzo", "Calvino", "Italiano", 10).getIdentificativoIsbn();
		String due = books.createDtoInParam("Libro due", "romanzo", "Calvino", "Italiano", 0.1).getIdentificativoIsbn();
		books.createDtoInParam("Libro tre", "Saggio", "Asimov", "Inglese", 0.2);
		users.createDtoin("Anna", "Rossi", "anna@test.it");
		users.createDtoin("Luca", "Verdi", "luca@test.it");
		users.bookAssignment("anna@test.it", "Libro uno", uno);
		users.bookAssignment("anna@test.it", "Libro due", due);

		mvc.perform(get("/api/stats")).andExpect(status().isOk())
				.andExpect(jsonPath("$.libri.totale").value(3))
				.andExpect(jsonPath("$.libri.assegnati").value(2))
				.andExpect(jsonPath("$.libri.disponibili").value(1))
				.andExpect(jsonPath("$.libri.prezzoMedio").value(3.43))
				.andExpect(jsonPath("$.libri.prezzoMinimo").value(0.1))
				.andExpect(jsonPath("$.libri.prezzoMassimo").value(10.0))
				.andExpect(jsonPath("$.libri.valoreTotale").value(10.3))
				.andExpect(jsonPath("$.libri.perAutore[*].nome").value(contains("Calvino", "Asimov")))
				.andExpect(jsonPath("$.libri.perAutore[*].totale").value(contains(2, 1)))
				// maiuscole e minuscole non creano voci diverse
				.andExpect(jsonPath("$.libri.perTipologia[*].totale").value(contains(2, 1)))
				.andExpect(jsonPath("$.libri.perLingua[*].nome").value(contains("Italiano", "Inglese")))
				// un utente con due libri conta una volta sola
				.andExpect(jsonPath("$.utenti.totale").value(2))
				.andExpect(jsonPath("$.utenti.conLibri").value(1))
				.andExpect(jsonPath("$.utenti.senzaLibri").value(1));

		// i dati sono sempre aggiornati
		users.removeBook("anna@test.it", "Libro uno");
		books.deleteBook(uno);
		mvc.perform(get("/api/stats"))
				.andExpect(jsonPath("$.libri.totale").value(2))
				.andExpect(jsonPath("$.libri.assegnati").value(1));
	}

	@Test
	void classifiche_mostranoAlMassimoDieciVoci() throws Exception {
		for (int i = 10; i < 22; i++) {
			books.createDtoInParam("Libro " + i, "Romanzo", "Autore " + i, "Italiano", 10);
		}

		mvc.perform(get("/api/stats")).andExpect(jsonPath("$.libri.perAutore", hasSize(10)));
	}

}

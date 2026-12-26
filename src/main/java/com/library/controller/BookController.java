package com.library.controller;

import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.library.model.dto.LibroDtoIn;
import com.library.model.dto.LibroDtoOut;
import com.library.model.dto.LibroFiltro;
import com.library.model.service.BookServ;
import com.library.model.service.Messages;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;

@RestController
@RequestMapping("/api/books")
public class BookController {
	
	/**
	 * TODO
	 * CRUD					<V>
	 *	CREATE				<V>
	 *	READ				<V>
	 *	UPDATE				<V>
	 *	DELETE				<V>
	 * OPERAZIONI BATCH		<V>
	 * EXPORT CSV			<V>
	 * PAGINAZIONE & SORT	<V>
	 * RICERCA AVANZATA		<V>
	 * VALIDAZIONE INPUT	<V>
	 * STATISTICHE			<V>
	 * LOG ATTIVITÀ			<V>
	 * GESTIONE ERRORI		<V>
	 * SUPPORTO LINGUA		<V>
	 */
	
	@Autowired
	private BookServ serv;

	@Operation(summary = "Crea libro", description = "Inserisci un nuovo libro nel sistema con dei parametri")
	@PostMapping("/create")
	public LibroDtoIn createBookParam(@RequestParam String title, @RequestParam String type, @RequestParam String author, @RequestParam String language, @RequestParam double price) {

		return serv.createDtoInParam(title, type, author, language, price);
	}
	
	@Operation(summary = "Crea una serie di libri json", description = "Inserisci uno o più libri tramite JSON",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
					mediaType = "application/json", examples = @ExampleObject("""
							[
							  {"titolo": "L'isola di Arturo", "tipologia": "Romanzo", "autore": "Elsa Morante", "linguaggio": "Italiano", "costo": 12.5},
							  {"titolo": "It", "tipologia": "Horror", "autore": "Stephen King", "linguaggio": "Italiano", "costo": 19.9}
							]"""))))
	@PostMapping("createList/")
	public String createListBookJson(@RequestBody List <LibroDtoIn> updatedBook) {
		serv.createListBookJson(updatedBook);
		
		return Messages.get("conferma.libri.creati");
	}
	
	@Operation(summary = "Elenco libri", description = "Restituisce tutti i libri, ordinati per titolo")
	@GetMapping("/all")
	public List<LibroDtoOut> findAllBooks() {

		return serv.findAllBooks();
	}

	@Operation(summary = "Cerca libri", description = "Cerca i libri con filtri facoltativi, una pagina alla volta. "
			+ "Ordinamento: sort=campo,asc oppure sort=campo,desc, con campo tra titolo, autore, tipologia, linguaggio e costo")
	@GetMapping("/search")
	public PagedModel<LibroDtoOut> searchBooks(@ParameterObject LibroFiltro filter,
			@ParameterObject @PageableDefault(size = 20, sort = "titolo") Pageable pageable) {

		return new PagedModel<>(serv.searchBooks(filter, pageable));
	}

	@Operation(summary = "Esporta libri in CSV", description = "Scarica un file CSV con tutti i risultati della ricerca, "
			+ "con gli stessi filtri e ordinamento di /search. Il file si apre direttamente con Excel in italiano")
	@GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
	public ResponseEntity<String> exportBooks(@ParameterObject LibroFiltro filter,
			@ParameterObject @SortDefault("titolo") Sort sort) {

		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"libri.csv\"")
				.body(serv.exportBooks(filter, sort));
	}

	@Operation(summary = "Trova libro", description = "Trova il libro con gli stessi campi inseriti")
	@GetMapping("/find")
	public LibroDtoOut findBook(@RequestParam String title, @RequestParam String isbnId) {

		return serv.findBook(title, isbnId);
	}

	@Operation(summary = "Cancella libro", description = "Cancella il libro secondo i filtri inseriti")
	@DeleteMapping("/remove")
	public String deleteBook(@RequestParam String isbnId) {

		serv.deleteBook(isbnId);
		return Messages.get("conferma.libro.rimosso", isbnId);
	}

	@Operation(summary = "Cancella una serie di libri", description = "Cancella tutti i libri con gli ISBN indicati. "
			+ "Se uno non esiste non ne viene cancellato nessuno",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
					mediaType = "application/json", examples = @ExampleObject("""
							["PRIMO-ISBN", "SECONDO-ISBN"]"""))))
	@PostMapping("/removeList")
	public String deleteBooks(@RequestBody List<String> isbnList) {

		return Messages.get("conferma.libri.rimossi", serv.deleteBooks(isbnList));
	}

	@Operation(summary = "Modifica libro", description = "Modifica i campi del libro tramite JSON")
	@PatchMapping("modify/{isbnId}")
	public LibroDtoOut modifyBookJson(@PathVariable String isbnId, @RequestBody LibroDtoIn updatedBook) {

		return serv.modifyBookJson(isbnId, updatedBook);
	}

	@Operation(summary = "Modifica libro", description = "Modifica i campi del libro tramite il codice ISBN")
	@PatchMapping("/modify/param")
	public LibroDtoOut modifyBook(@RequestParam String isbnId, @RequestParam(required = false) String title,
			@RequestParam(required = false) String type, @RequestParam(required = false) String author,
			@RequestParam(required = false) String language, @RequestParam(required = false) Double price) {

		return serv.modifyBookParam(isbnId, title, type, author, language, price);

	}

}

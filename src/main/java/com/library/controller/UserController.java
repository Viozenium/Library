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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.library.model.dto.StoricoDto;
import com.library.model.dto.UserDtoIn;
import com.library.model.dto.UserDtoOut;
import com.library.model.dto.UserFiltro;
import com.library.model.service.Messages;
import com.library.model.service.UserServ;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/users")
public class UserController {
	
	/**
	 * TODO
	 * CRUD					<V>
	 *	CREATE				<V>
	 *	READ				<V>
	 *	UPDATE				<V>
	 *	DELETE				<V>
	 * OPERAZIONI BATCH		<V>
	 * EXPORT CSV			<V>
	 * VALIDAZIONE INPUT	<V>
	 * LOG ATTIVITÀ			<V>
	 * GESTIONE ERRORI		<V>
	 * SUPPORTO LINGUA		<V>
	 * PAGINAZIONE & FILTRI	<V>
	 * VERIFICA ESISTENZA	<V>
	 * RESET DATI			<V>
	 * AUDIT TRAIL			<V>
	 * STATISTICHE SISTEMA	<V>
	 * ENDPOINT TEST		<V>
	 * CONTROLLO ACQUISTO	<V>
	 */

	@Autowired
	private UserServ user;

	@Operation(summary = "Registra un nuovo utente", description = "Registra un nuovo utente nel sistema")
	@PostMapping("/create")
	public UserDtoIn saveUser(@RequestParam @NotBlank String nome, @RequestParam @NotBlank String cognome,
			@RequestParam @NotBlank String email) {
		return user.createDtoin(nome, cognome, email);
	}

	@Operation(summary = "Registra una serie di utenti", description = "Registra uno o più utenti tramite JSON. "
			+ "Se uno non è valido non ne viene registrato nessuno",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
					mediaType = "application/json", examples = @ExampleObject("""
							[
							  {"name": "Anna", "surname": "Rossi", "email": "anna@test.it"},
							  {"name": "Luca", "surname": "Verdi", "email": "luca@test.it"}
							]"""))))
	@PostMapping("/createList")
	public String createListUserJson(@RequestBody List<UserDtoIn> newUsers) {

		return Messages.get("conferma.utenti.registrati", user.createListUserJson(newUsers));
	}

	@Operation(summary = "Assegna libro", description = "Assegna un libro a utente indicato")
	@PatchMapping("/buy")
	public UserDtoOut assignUserBook(@RequestParam @NotBlank String email, @RequestParam @NotBlank String bookName,
			@RequestParam @NotBlank String codiceISBN) {

		return user.bookAssignment(email, bookName, codiceISBN);

	}

	@Operation(summary = "Passa libro", description = "Passa un libro da un utente (daEmail) a un altro (aEmail), "
			+ "senza doverlo prima restituire. Chi lo riceve non può avere più di 5 libri")
	@PatchMapping("/transfer")
	public UserDtoOut transferBook(@RequestParam @NotBlank String daEmail, @RequestParam @NotBlank String aEmail,
			@RequestParam @NotBlank String codiceISBN) {

		return user.transferBook(daEmail, aEmail, codiceISBN);
	}

	@Operation(summary = "Elenco utenti", description = "Restituisce tutti gli utenti con i loro libri, ordinati per cognome e nome")
	@GetMapping("/all")
	public List<UserDtoOut> findAllUsers() {

		return user.findAllUsers();
	}

	@Operation(summary = "Cerca utenti", description = "Cerca gli utenti con filtri facoltativi, una pagina alla volta. "
			+ "Ordinamento: sort=campo,asc oppure sort=campo,desc, con campo tra nome, cognome e email")
	@GetMapping("/search")
	public PagedModel<UserDtoOut> searchUsers(@ParameterObject UserFiltro filter,
			@ParameterObject @PageableDefault(size = 20, sort = { "cognome", "nome" }) Pageable pageable) {

		return new PagedModel<>(user.searchUsers(filter, pageable));
	}

	@Operation(summary = "Esporta utenti in CSV", description = "Scarica un file CSV con tutti i risultati della ricerca, "
			+ "con gli stessi filtri e ordinamento di /search. Il file si apre direttamente con Excel in italiano")
	@GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
	public ResponseEntity<String> exportUsers(@ParameterObject UserFiltro filter,
			@ParameterObject @SortDefault({ "cognome", "nome" }) Sort sort) {

		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"utenti.csv\"")
				.body(user.exportUsers(filter, sort));
	}

	@Operation(summary = "Trova una persona", description = "Ricerca una persona tramite Email")
	@GetMapping("/find")
	public UserDtoOut findUser(@RequestParam @NotBlank String email) {

		return user.findUser(email);
	}

	@Operation(summary = "Storico utente", description = "Elenca le modifiche di un utente dalla più recente: "
			+ "dati personali e libri presi, passati e restituiti")
	@GetMapping("/history")
	public PagedModel<StoricoDto> findHistory(@RequestParam @NotBlank String email,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {

		return new PagedModel<>(user.findHistory(email, page, size));
	}

	@Operation(summary = "Rimuovi una persona", description = "rimuovi una persona tramite Email")
	@DeleteMapping("/delete")
	public String deleteUser(@RequestParam @NotBlank String email) {

		return user.removeUser(email);
	}

	@Operation(summary = "Rimuovi una serie di utenti", description = "Rimuove tutti gli utenti con le email indicate; "
			+ "i loro libri tornano disponibili. Se uno non esiste non ne viene rimosso nessuno",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
					mediaType = "application/json", examples = @ExampleObject("""
							["anna@test.it", "luca@test.it"]"""))))
	@PostMapping("/removeList")
	public String removeUsers(@RequestBody List<String> emails) {

		return Messages.get("conferma.utenti.rimossi", user.removeUsers(emails));
	}

	@Operation(summary = "Modifica parametri", description = "modifica i parametri di una persona tramite Json")
	@PatchMapping("/modify/json")
	public UserDtoOut modifyUserJson(@RequestParam @NotBlank String email, @Valid @RequestBody UserDtoIn us) {

		return user.modifyUserJson(email, us);
	}

	@Operation(summary = "Modifica parametri", description = "modifica i parametri di una persona tramite campi specifici")
	@PatchMapping("/modify/param")
	public UserDtoOut modifyUserParam(@RequestParam @NotBlank String email,
										@RequestParam(required = false) @Pattern(regexp = "(?s).*\\S.*") String nome,
										@RequestParam(required = false) @Pattern(regexp = "(?s).*\\S.*") String cognome) {

		return user.modifyUserParams(nome, cognome, email);
	}

	@Operation(summary = "Rimuovi Libro", description = "Rimuovi il libro allegato a un User")
	@PatchMapping("/remove")
	public UserDtoOut removeBook(@RequestParam @NotBlank String email, @RequestParam @NotBlank String nomeLibro) {

		return user.removeBook(email, nomeLibro);
	}

	@Operation(summary = "Resetta utente", description = "Restituisce tutti i libri di un utente. "
			+ "Nome, cognome ed email restano invariati")
	@PatchMapping("/reset")
	public UserDtoOut resetUser(@RequestParam @NotBlank String email) {

		return user.resetUser(email);
	}

}

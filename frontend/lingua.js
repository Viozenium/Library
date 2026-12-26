/*
 * Lingua della pagina: italiano o inglese.
 * In index.html e in app.js i testi sono scritti in italiano; qui ci sono le traduzioni.
 * Un testo nuovo va aggiunto a INGLESE, altrimenti resta in italiano.
 */

const INGLESE = {
	// intestazione
	"Sezioni": "Sections",
	"Libri": "Books",
	"Utenti": "Users",
	"Statistiche": "Statistics",
	"Apri Swagger": "Open Swagger",
	"Lingua della pagina": "Page language",

	// elenchi e filtri
	"Pagine dei libri": "Book pages",
	"Pagine degli utenti": "User pages",
	"Precedente": "Previous",
	"Successiva": "Next",
	"Pagina {0} di {1}": "Page {0} of {1}",
	"Libri: {0}": "Books: {0}",
	"Libri trovati: {0}": "Books found: {0}",
	"Utenti: {0}": "Users: {0}",
	"Utenti trovati: {0}": "Users found: {0}",
	"Cerca per titolo, autore, tipologia o ISBN": "Search by title, author, genre or ISBN",
	"Cerca per nome o email": "Search by name or email",
	"Ordina per": "Sort by",
	"Prezzo, dal più basso": "Price, lowest first",
	"Prezzo, dal più alto": "Price, highest first",
	"Altri filtri": "More filters",
	"Altri filtri (attivi: {0})": "More filters (active: {0})",
	"Prezzo minimo": "Minimum price",
	"Prezzo massimo": "Maximum price",
	"Tutti": "All",
	"Disponibili": "Available",
	"Assegnati": "Assigned",
	"Azzera i filtri": "Clear filters",
	"Esporta CSV": "Export CSV",
	"File {0} scaricato": "File {0} downloaded",
	"File {0} scaricato, solo con i risultati della ricerca": "File {0} downloaded, with the search results only",

	// libri
	"Titolo": "Title",
	"Autore": "Author",
	"Tipologia": "Genre",
	"Lingua": "Language",
	"Prezzo": "Price",
	"Prezzo in euro": "Price in euros",
	"Stato": "Status",
	"Disponibile": "Available",
	"Assegnato a ": "Assigned to ",
	"Nuovo libro": "New book",
	"Aggiungi più libri": "Add several books",
	"Elimina più libri": "Delete several books",
	"Nessun libro corrisponde alla ricerca.": "No book matches the search.",
	"Lo scaffale è vuoto. Crea il primo libro.": "The shelf is empty. Create the first book.",
	"Scegli un libro dallo scaffale per vederne i dettagli.": "Choose a book from the shelf to see its details.",
	"Segna come restituito": "Mark as returned",
	"Assegna a un utente": "Assign to a user",
	"Passa a un altro utente": "Pass to another user",
	"Modifica": "Edit",
	"Elimina": "Delete",
	"Assegna «{0}»": "Assign “{0}”",
	"Email dell'utente": "User's email",
	"Assegna": "Assign",
	"Libro assegnato a {0}": "Book assigned to {0}",
	"Passa «{0}»": "Pass “{0}”",
	"Ora è di {0}. Chi lo riceve non può avere più di {1} libri.":
		"It now belongs to {0}. The new owner cannot have more than {1} books.",
	"Email di chi lo riceve": "New owner's email",
	"{0}, libri: {1}": "{0}, books: {1}",
	"Passa il libro": "Pass the book",
	"«{0}» passato a {1}": "“{0}” passed to {1}",
	"«{0}» restituito": "“{0}” returned",
	"Modifica libro": "Edit book",
	"Salva": "Save",
	"Libro modificato": "Book updated",
	"Eliminare «{0}»?": "Delete “{0}”?",
	"Il libro verrà cancellato dal database. L'operazione non si può annullare.":
		"The book will be deleted from the database. This cannot be undone.",
	"Libro eliminato": "Book deleted",
	"Crea libro": "Create book",
	"Libro creato": "Book created",
	"Se un libro non è valido, non ne viene salvato nessuno.": "If one book is not valid, none of them is saved.",
	"Crea libri": "Create books",
	"Aggiungi un altro libro": "Add another book",
	"Libri creati: {0}": "Books created: {0}",
	"I libri scelti verranno cancellati dal database. L'operazione non si può annullare.":
		"The selected books will be deleted from the database. This cannot be undone.",
	"{0}, assegnato a {1}": "{0}, assigned to {1}",

	// utenti
	"Nome": "First name",
	"Cognome": "Last name",
	"Nuovo utente": "New user",
	"Aggiungi più utenti": "Add several users",
	"Elimina più utenti": "Delete several users",
	"Nessun utente corrisponde alla ricerca.": "No user matches the search.",
	"Nessun utente registrato.": "No registered users.",
	"Scegli un utente dall'elenco per vederne i libri.": "Choose a user from the list to see their books.",
	"Passa": "Pass",
	"Restituisci": "Return",
	"Posto libero": "Free slot",
	"Libri in possesso: {0} su {1}": "Books held: {0} of {1}",
	"Assegna un libro": "Assign a book",
	"Restituisci tutti i libri": "Return all books",
	"Assegna un libro a {0}": "Assign a book to {0}",
	"ISBN (scrivi il titolo per cercarlo)": "ISBN (type the title to find it)",
	"Libro assegnato": "Book assigned",
	"Modifica utente": "Edit user",
	"Utente modificato": "User updated",
	"Restituire tutti i libri di {0}?": "Return all of {0}'s books?",
	"Torneranno disponibili: {0}. Nome, cognome ed email non cambiano.":
		"These will be available again: {0}. Name and email do not change.",
	"«{0}»": "“{0}”",
	"Restituisci tutti": "Return all",
	"Libri restituiti": "Books returned",
	"Eliminare {0}?": "Delete {0}?",
	"I libri in suo possesso torneranno disponibili. L'operazione non si può annullare.":
		"The books they hold will be available again. This cannot be undone.",
	"Utente eliminato": "User deleted",
	"Registra": "Register",
	"Utente registrato": "User registered",
	"Se un utente non è valido, non ne viene salvato nessuno.": "If one user is not valid, none of them is saved.",
	"Registra utenti": "Register users",
	"Aggiungi un altro utente": "Add another user",
	"I libri in loro possesso torneranno disponibili. L'operazione non si può annullare.":
		"The books they hold will be available again. This cannot be undone.",

	// storico
	"Storico": "History",
	"Mostra le precedenti": "Show earlier changes",
	"Nessuna modifica registrata finora.": "No changes recorded so far.",

	// finestra
	"Annulla": "Cancel",
	"Seleziona tutti": "Select all",
	"Seleziona almeno un elemento.": "Select at least one item.",
	"Elimina selezionati": "Delete selected",
	"Non c'è nulla da eliminare in questa pagina.": "There is nothing to delete on this page.",
	"Qui trovi solo gli elementi della pagina che stai guardando.": "Only the items on the page you are viewing are listed.",

	// statistiche
	"{0} assegnati, {1} disponibili": "{0} assigned, {1} available",
	"{0} con almeno un libro": "{0} with at least one book",
	"Prezzo medio": "Average price",
	"da {0} a {1}": "from {0} to {1}",
	"Valore totale": "Total value",
	"Libri per autore": "Books by author",
	"Libri per tipologia": "Books by genre",
	"Libri per lingua": "Books by language",
	"{0} dei libri": "{0} of the books",
	"Non indicato": "Not specified",
	"Nessun libro da contare.": "No books to count.",
	"Altri libri fuori classifica: {0}": "Other books not in the ranking: {0}",

	// errori
	"Il server non risponde. Controlla che l'applicazione sia avviata.":
		"The server is not responding. Check that the application is running.",
	"Errore del server ({0})": "Server error ({0})",
};

const LINGUE = ["it", "en"];
let lingua = linguaIniziale();
let formati;

/** L'ultima lingua scelta; la prima volta quella del browser, o l'italiano se non è disponibile. */
function linguaIniziale() {
	const preferite = [localStorage.getItem("lingua"), ...navigator.languages.map((l) => l.slice(0, 2).toLowerCase())];
	return preferite.find((l) => LINGUE.includes(l)) || "it";
}

/** Traduce un testo e inserisce i valori al posto di {0}, {1}... */
function t(testo, ...valori) {
	const tradotto = (lingua === "en" && INGLESE[testo]) || testo;
	return tradotto.replace(/\{(\d)\}/g, (_, n) => valori[n]);
}

// testi scritti in index.html, da ricordare in italiano per poter cambiare lingua più volte
const testiFissi = [];
const nodi = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
while (nodi.nextNode()) {
	const nodo = nodi.currentNode;
	const testo = nodo.data.trim();
	if (testo in INGLESE) testiFissi.push(() => (nodo.data = t(testo)));
}
for (const nodo of document.querySelectorAll("[aria-label]")) {
	const testo = nodo.getAttribute("aria-label");
	testiFissi.push(() => nodo.setAttribute("aria-label", t(testo)));
}

/** Imposta la lingua dei testi fissi, delle date e dei numeri. Il resto va ridisegnato. */
function impostaLingua(nuova) {
	lingua = nuova;
	document.documentElement.lang = lingua;
	testiFissi.forEach((traduci) => traduci());
	for (const b of document.querySelectorAll("[data-lingua]")) {
		b.setAttribute("aria-pressed", b.dataset.lingua === lingua);
	}

	const paese = lingua === "en" ? "en-GB" : "it-IT";
	formati = {
		prezzo: new Intl.NumberFormat(paese, { style: "currency", currency: "EUR" }),
		intero: new Intl.NumberFormat(paese),
		percentuale: new Intl.NumberFormat(paese, { style: "percent", maximumFractionDigits: 1 }),
		dataOra: new Intl.DateTimeFormat(paese, { dateStyle: "medium", timeStyle: "short" }),
	};
}

impostaLingua(lingua);

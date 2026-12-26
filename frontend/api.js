/*
 * Chiamate alle API di Library.
 * Ogni funzione corrisponde a un endpoint di BookController o UserController.
 */

/** Esegue la richiesta. In caso di errore lancia il messaggio inviato dal server. */
async function chiama(metodo, percorso, { parametri, json } = {}) {
	const query = parametri ? "?" + new URLSearchParams(parametri) : "";
	// il server risponde nella lingua della pagina
	const opzioni = { method: metodo, headers: { "Accept-Language": lingua } };
	if (json !== undefined) {
		opzioni.headers["Content-Type"] = "application/json";
		opzioni.body = JSON.stringify(json);
	}

	let risposta;
	try {
		risposta = await fetch("/api" + percorso + query, opzioni);
	} catch {
		throw new Error(t("Il server non risponde. Controlla che l'applicazione sia avviata."));
	}

	// un file va salvato così com'è
	if (risposta.ok && (risposta.headers.get("Content-Type") || "").includes("csv")) return risposta.blob();

	const testo = await risposta.text();
	const isJson = (risposta.headers.get("Content-Type") || "").includes("json");
	const corpo = isJson && testo ? JSON.parse(testo) : testo;

	if (!risposta.ok) {
		const errore = new Error(corpo?.detail || t("Errore del server ({0})", risposta.status));
		errore.stato = risposta.status;
		throw errore;
	}
	return corpo;
}

const api = {
	libri: {
		crea: (parametri) => chiama("POST", "/books/create", { parametri }),
		creaLista: (json) => chiama("POST", "/books/createList/", { json }),
		cerca: (parametri) => chiama("GET", "/books/search", { parametri }),
		esporta: (parametri) => chiama("GET", "/books/export", { parametri }),
		trova: (title, isbnId) => chiama("GET", "/books/find", { parametri: { title, isbnId } }),
		elimina: (isbnId) => chiama("DELETE", "/books/remove", { parametri: { isbnId } }),
		eliminaLista: (json) => chiama("POST", "/books/removeList", { json }),
		modifica: (isbnId, campi) => chiama("PATCH", "/books/modify/param", { parametri: { isbnId, ...campi } }),
		// l'unico endpoint che permette di cambiare anche l'ISBN
		modificaJson: (isbnId, json) => chiama("PATCH", "/books/modify/" + encodeURIComponent(isbnId), { json }),
	},
	utenti: {
		crea: (parametri) => chiama("POST", "/users/create", { parametri }),
		creaLista: (json) => chiama("POST", "/users/createList", { json }),
		cerca: (parametri) => chiama("GET", "/users/search", { parametri }),
		esporta: (parametri) => chiama("GET", "/users/export", { parametri }),
		trova: (email) => chiama("GET", "/users/find", { parametri: { email } }),
		storico: (email, page) => chiama("GET", "/users/history", { parametri: { email, page, size: 10 } }),
		elimina: (email) => chiama("DELETE", "/users/delete", { parametri: { email } }),
		eliminaLista: (json) => chiama("POST", "/users/removeList", { json }),
		modifica: (email, json) => chiama("PATCH", "/users/modify/json", { parametri: { email }, json }),
		assegna: (email, bookName, codiceISBN) =>
			chiama("PATCH", "/users/buy", { parametri: { email, bookName, codiceISBN } }),
		passa: (daEmail, aEmail, codiceISBN) =>
			chiama("PATCH", "/users/transfer", { parametri: { daEmail, aEmail, codiceISBN } }),
		restituisci: (email, nomeLibro) => chiama("PATCH", "/users/remove", { parametri: { email, nomeLibro } }),
		restituisciTutti: (email) => chiama("PATCH", "/users/reset", { parametri: { email } }),
	},
	statistiche: () => chiama("GET", "/stats"),
};

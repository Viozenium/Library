/*
 * Interfaccia di Library: disegna la pagina e usa le funzioni di api.js.
 */

const $ = (id) => document.getElementById(id);
const MAX_LIBRI = 5; // limite per utente imposto dal server

/** Crea un elemento. I testi passano sempre da textContent, mai da innerHTML. */
function el(tag, proprieta = {}, ...figli) {
	const nodo = Object.assign(document.createElement(tag), proprieta);
	nodo.append(...figli.filter((f) => f != null));
	return nodo;
}

const bottone = (testo, onclick, className = "") =>
	el("button", { type: "button", textContent: testo, onclick, className });

function avvisa(testo, errore = false) {
	const a = $("avviso");
	a.textContent = testo;
	a.className = errore ? "errore" : "";
	a.hidden = false;
	clearTimeout(avvisa.timer);
	avvisa.timer = setTimeout(() => (a.hidden = true), errore ? 8000 : 4000);
}

/** Esegue un'azione e mostra l'eventuale errore. */
async function prova(azione) {
	try {
		await azione();
	} catch (e) {
		avvisa(e.message, true);
	}
}

// ---------------------------------------------------------- DATI ---------------------------------------------------------
// Gli elenchi arrivano dal server; "aperto" indica quale scheda mostrare.

let libri = [];
let utenti = [];
const aperto = { isbn: null, email: null };

/** Rilegge gli elenchi dal server e ridisegna la pagina. */
async function aggiorna() {
	[libri, utenti] = await Promise.all([api.libri.elenco(), api.utenti.elenco()]);
	disegna();
}

function disegna() {
	disegnaLibri();
	disegnaUtenti();
}

/** Vero se uno dei campi contiene il testo cercato. */
const contiene = (cercato, ...campi) =>
	campi.some((c) => (c || "").toLowerCase().includes(cercato.trim().toLowerCase()));

const conteggio = (nome, visibili, totale) =>
	nome + ": " + (visibili === totale ? totale : visibili + " su " + totale);

/** Colore della copertina: sempre lo stesso per la stessa tipologia. */
function colore(tipologia = "") {
	let n = 0;
	for (const c of tipologia.toLowerCase()) n = (n * 31 + c.charCodeAt(0)) >>> 0;
	return "copertina-" + (n % 6);
}

// ------------------------------------------------------- FINESTRA --------------------------------------------------------

const CAMPI_LIBRO = [
	{ nome: "title", etichetta: "Titolo", minLength: 4 },
	{ nome: "type", etichetta: "Tipologia", minLength: 4 },
	{ nome: "author", etichetta: "Autore", minLength: 4 },
	{ nome: "language", etichetta: "Lingua", minLength: 2 },
	{ nome: "price", etichetta: "Prezzo in euro", type: "number", min: "0.01", step: "0.01" },
];

let invio = null;
let gruppo = [];

function aggiungiGruppo() {
	const campi = gruppo.map(({ nome, etichetta, suggerimenti, ...attributi }) => {
		const input = el("input", { name: nome, required: true, autocomplete: "off", ...attributi });
		const label = el("label", {}, etichetta, input);
		if (suggerimenti?.length) {
			const id = "suggerimenti-" + nome;
			input.setAttribute("list", id);
			label.append(el("datalist", { id }, ...suggerimenti.map((value) => el("option", { value }))));
		}
		return label;
	});
	$("finestra-campi").append(el("fieldset", {}, ...campi));
}

/** Apre la finestra. "conferma" riceve i valori (un elenco se "multiplo") e può lanciare un errore. */
function apriFinestra({ titolo, testo = "", campi = [], pulsante, pericolo = false, multiplo = false, conferma }) {
	$("finestra-titolo").textContent = titolo;
	$("finestra-testo").textContent = testo;
	$("finestra-errore").textContent = "";
	$("finestra-conferma").textContent = pulsante;
	$("finestra-conferma").classList.toggle("pericolo", pericolo);
	$("finestra-aggiungi").hidden = !multiplo;
	$("finestra-campi").replaceChildren();
	gruppo = campi;
	if (campi.length) aggiungiGruppo();

	invio = () => {
		const valori = [...$("finestra-campi").children].map((f) =>
			Object.fromEntries([...f.querySelectorAll("input")].map((i) => [i.name, i.value.trim()])));
		return conferma(multiplo ? valori : valori[0]);
	};
	$("finestra").showModal();
}

$("finestra-aggiungi").onclick = () => {
	aggiungiGruppo();
	$("finestra-campi").lastElementChild.querySelector("input").focus();
};
$("finestra-annulla").onclick = () => $("finestra").close();
$("finestra-form").onsubmit = async (evento) => {
	evento.preventDefault();
	const pulsante = $("finestra-conferma");
	pulsante.disabled = true;
	$("finestra-errore").textContent = "";
	try {
		await invio();
		$("finestra").close();
		await prova(aggiorna);
	} catch (e) {
		$("finestra-errore").textContent = e.message;
	} finally {
		pulsante.disabled = false;
	}
};

/** Restituisce solo i campi cambiati rispetto ai valori di partenza. */
const modificati = (nuovi, vecchi) =>
	Object.fromEntries(Object.entries(nuovi).filter(([k, v]) => v !== String(vecchi[k] ?? "").trim()));

// --------------------------------------------------------- LIBRI ---------------------------------------------------------

const prezzo = new Intl.NumberFormat("it-IT", { style: "currency", currency: "EUR" });
const proprietario = (l) => (l.proprietario && l.proprietario !== "Non venduto" ? l.proprietario : null);

function disegnaLibri() {
	const visibili = libri.filter((l) =>
		contiene($("filtro-libri").value, l.titolo, l.autore, l.tipologia, l.identificativoIsbn));
	$("conteggio-libri").textContent = conteggio("Libri", visibili.length, libri.length);

	$("scaffale").replaceChildren(...visibili.map((l) => {
		const dorso = bottone("", () => apriLibro(l.identificativoIsbn), "dorso " + colore(l.tipologia));
		dorso.title = l.titolo + ", " + l.autore;
		if (l.identificativoIsbn === aperto.isbn) dorso.setAttribute("aria-current", "true");
		dorso.append(el("span", { textContent: l.titolo }));
		return dorso;
	}));
	if (!visibili.length) {
		$("scaffale").append(el("p", {
			textContent: libri.length ? "Nessun libro corrisponde alla ricerca." : "Lo scaffale è vuoto. Crea il primo libro.",
		}));
	}

	const l = libri.find((x) => x.identificativoIsbn === aperto.isbn);
	if (l) mostraLibro(l);
	else $("dettaglio-libro").replaceChildren(
		el("p", { className: "vuoto", textContent: "Scegli un libro dallo scaffale per vederne i dettagli." }));
}

function apriLibro(isbn) {
	aperto.isbn = isbn;
	location.hash = "libri";
	disegna();
}

function mostraLibro(l) {
	const chi = proprietario(l);
	const dato = (nome, valore) => el("div", {}, el("dt", { textContent: nome }), el("dd", {}, valore));

	$("dettaglio-libro").replaceChildren(
		el("div", { className: "copertina " + colore(l.tipologia) },
			el("strong", { textContent: l.titolo }), el("span", { textContent: l.autore })),
		el("div", { className: "scheda" },
			el("h2", { textContent: l.titolo }),
			el("dl", {},
				dato("Autore", l.autore), dato("Tipologia", l.tipologia), dato("Lingua", l.linguaggio),
				dato("Prezzo", prezzo.format(l.costo)), dato("ISBN", l.identificativoIsbn),
				dato("Stato", chi
					? el("span", {}, "Assegnato a ", bottone(chi, () => apriUtente(chi), "collegamento"))
					: "Disponibile")),
			el("div", { className: "azioni" },
				chi
					? bottone("Segna come restituito", () => prova(() => restituisci(chi, l)), "principale")
					: bottone("Assegna a un utente", () => finestraAssegna(l), "principale"),
				bottone("Modifica", () => finestraModificaLibro(l)),
				bottone("Elimina", () => finestraEliminaLibro(l), "pericolo")))
	);
}

function finestraAssegna(l) {
	apriFinestra({
		titolo: "Assegna «" + l.titolo + "»",
		campi: [{ nome: "email", etichetta: "Email dell'utente", type: "email", suggerimenti: utenti.map((u) => u.email) }],
		pulsante: "Assegna",
		conferma: async ({ email }) => {
			await api.utenti.assegna(email, l.titolo, l.identificativoIsbn);
			avvisa("Libro assegnato a " + email);
		},
	});
}

async function restituisci(email, l) {
	await api.utenti.restituisci(email, l.titolo);
	avvisa("«" + l.titolo + "» restituito");
	await aggiorna();
}

function finestraModificaLibro(l) {
	const vecchi = {
		title: l.titolo, type: l.tipologia, author: l.autore, language: l.linguaggio,
		price: l.costo, isbn: l.identificativoIsbn,
	};
	apriFinestra({
		titolo: "Modifica libro",
		campi: [...CAMPI_LIBRO, { nome: "isbn", etichetta: "ISBN" }].map((c) => ({ ...c, value: vecchi[c.nome] ?? "" })),
		pulsante: "Salva",
		conferma: async (nuovi) => {
			const c = modificati(nuovi, vecchi);
			if (!Object.keys(c).length) return;
			const isbn = l.identificativoIsbn;
			const aggiornato = c.isbn === undefined
				? await api.libri.modifica(isbn, c)
				: await api.libri.modificaJson(isbn, {
					identificativoIsbn: c.isbn, titolo: c.title, tipologia: c.type,
					autore: c.author, linguaggio: c.language, costo: c.price,
				});
			aperto.isbn = aggiornato.identificativoIsbn;
			avvisa("Libro modificato");
		},
	});
}

function finestraEliminaLibro(l) {
	apriFinestra({
		titolo: "Eliminare «" + l.titolo + "»?",
		testo: "Il libro verrà cancellato dal database. L'operazione non si può annullare.",
		pulsante: "Elimina",
		pericolo: true,
		conferma: async () => {
			await api.libri.elimina(l.identificativoIsbn);
			avvisa("Libro eliminato");
		},
	});
}

$("filtro-libri").oninput = disegnaLibri;

$("nuovo-libro").onclick = () => apriFinestra({
	titolo: "Nuovo libro",
	campi: CAMPI_LIBRO,
	pulsante: "Crea libro",
	conferma: async (valori) => {
		aperto.isbn = (await api.libri.crea(valori)).identificativoIsbn;
		avvisa("Libro creato");
	},
});

$("nuovi-libri").onclick = () => apriFinestra({
	titolo: "Aggiungi più libri",
	testo: "Se un libro non è valido, non ne viene salvato nessuno.",
	campi: CAMPI_LIBRO,
	pulsante: "Crea libri",
	multiplo: true,
	conferma: async (righe) => {
		await api.libri.creaLista(righe.map((r) => ({
			titolo: r.title, tipologia: r.type, autore: r.author, linguaggio: r.language, costo: r.price,
		})));
		avvisa("Libri creati: " + righe.length);
	},
});

// -------------------------------------------------------- UTENTI ---------------------------------------------------------

function disegnaUtenti() {
	const visibili = utenti.filter((u) => contiene($("filtro-utenti").value, u.name + " " + u.surname, u.email));
	$("conteggio-utenti").textContent = conteggio("Utenti", visibili.length, utenti.length);

	$("elenco-utenti").replaceChildren(...visibili.map((u) => {
		const riga = bottone("", () => apriUtente(u.email), "riga");
		if (u.email === aperto.email) riga.setAttribute("aria-current", "true");
		riga.append(el("strong", { textContent: u.name + " " + u.surname }), el("span", { textContent: u.email }));
		return riga;
	}));

	const u = utenti.find((x) => x.email === aperto.email);
	if (u) mostraUtente(u);
	else $("dettaglio-utente").replaceChildren(el("p", {
		className: "vuoto",
		textContent: utenti.length ? "Scegli un utente dall'elenco per vederne i libri." : "Nessun utente registrato.",
	}));
}

function apriUtente(email) {
	aperto.email = email;
	location.hash = "utenti";
	disegna();
}

function mostraUtente(u) {
	const suoi = u.booksInPossession || [];
	const posti = suoi.map((l) => el("li", {},
		bottone(l.titolo, () => apriLibro(l.identificativoIsbn), "collegamento"),
		el("span", { textContent: l.autore }),
		bottone("Restituisci", () => prova(() => restituisci(u.email, l)))));
	for (let i = suoi.length; i < MAX_LIBRI; i++) {
		posti.push(el("li", { className: "libero", textContent: "Posto libero" }));
	}

	$("dettaglio-utente").replaceChildren(
		el("div", { className: "scheda tessera" },
			el("h2", { textContent: u.name + " " + u.surname }),
			el("p", { textContent: u.email }),
			el("h3", { textContent: "Libri in possesso: " + suoi.length + " su " + MAX_LIBRI }),
			el("ol", {}, ...posti),
			el("div", { className: "azioni" },
				suoi.length < MAX_LIBRI ? bottone("Assegna un libro", () => finestraAssegnaA(u), "principale") : null,
				bottone("Modifica", () => finestraModificaUtente(u)),
				bottone("Elimina", () => finestraEliminaUtente(u), "pericolo")))
	);
}

function finestraAssegnaA(u) {
	const liberi = libri.filter((l) => !proprietario(l));
	apriFinestra({
		titolo: "Assegna un libro a " + u.name,
		campi: [
			{
				nome: "isbn", etichetta: "ISBN", suggerimenti: liberi.map((l) => l.identificativoIsbn),
				// se l'ISBN è di un libro disponibile, il titolo si compila da solo
				oninput: (evento) => {
					const l = liberi.find((x) => x.identificativoIsbn === evento.target.value.trim());
					if (l) $("finestra-campi").querySelector("[name=titolo]").value = l.titolo;
				},
			},
			{ nome: "titolo", etichetta: "Titolo" },
		],
		pulsante: "Assegna",
		conferma: async ({ isbn, titolo }) => {
			await api.utenti.assegna(u.email, titolo, isbn);
			avvisa("Libro assegnato");
		},
	});
}

const CAMPI_UTENTE = [
	{ nome: "nome", etichetta: "Nome" },
	{ nome: "cognome", etichetta: "Cognome" },
	{ nome: "email", etichetta: "Email", type: "email" },
];

function finestraModificaUtente(u) {
	const vecchi = { nome: u.name, cognome: u.surname, email: u.email };
	apriFinestra({
		titolo: "Modifica utente",
		campi: CAMPI_UTENTE.map((c) => ({ ...c, value: vecchi[c.nome] ?? "" })),
		pulsante: "Salva",
		conferma: async (nuovi) => {
			const c = modificati(nuovi, vecchi);
			if (!Object.keys(c).length) return;
			const aggiornato = await api.utenti.modifica(u.email, { name: c.nome, surname: c.cognome, email: c.email });
			aperto.email = aggiornato.email;
			avvisa("Utente modificato");
		},
	});
}

function finestraEliminaUtente(u) {
	apriFinestra({
		titolo: "Eliminare " + u.name + " " + u.surname + "?",
		testo: "I libri in suo possesso torneranno disponibili. L'operazione non si può annullare.",
		pulsante: "Elimina",
		pericolo: true,
		conferma: async () => {
			await api.utenti.elimina(u.email);
			avvisa("Utente eliminato");
		},
	});
}

$("filtro-utenti").oninput = disegnaUtenti;

$("nuovo-utente").onclick = () => apriFinestra({
	titolo: "Nuovo utente",
	campi: CAMPI_UTENTE,
	pulsante: "Registra",
	conferma: async (valori) => {
		aperto.email = (await api.utenti.crea(valori)).email;
		avvisa("Utente registrato");
	},
});

// --------------------------------------------------------- AVVIO ---------------------------------------------------------

function cambiaSezione() {
	const utenti = location.hash === "#utenti";
	$("sezione-libri").hidden = utenti;
	$("sezione-utenti").hidden = !utenti;
	for (const a of document.querySelectorAll("nav a")) {
		if ((a.hash === "#utenti") === utenti) a.setAttribute("aria-current", "page");
		else a.removeAttribute("aria-current");
	}
}

addEventListener("hashchange", cambiaSezione);
cambiaSezione();
prova(aggiorna);

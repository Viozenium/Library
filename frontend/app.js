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
// Ricerca, ordinamento e pagine sono calcolati dal server: qui si tiene solo la pagina visibile.
// "aperto" indica la scheda da mostrare, che può anche non essere nella pagina visibile.

const PER_PAGINA = { libri: 20, utenti: 10 };
const elenchi = {
	libri: { righe: [], pagina: 0, pagine: 0, totale: 0 },
	utenti: { righe: [], pagina: 0, pagine: 0, totale: 0 },
};
const aperto = { libro: null, utente: null };
const richieste = {};

/** Esegue una lettura; restituisce undefined se nel frattempo ne è partita una più recente. */
async function ultima(nome, lettura) {
	const numero = richieste[nome] = (richieste[nome] || 0) + 1;
	try {
		const esito = await lettura();
		return numero === richieste[nome] ? esito : undefined;
	} catch (e) {
		if (numero === richieste[nome]) throw e;
	}
}

/** Filtri compilati nel modulo, senza quelli vuoti. */
const filtri = (nome) =>
	Object.fromEntries([...new FormData($("filtri-" + nome))].filter(([, valore]) => valore.trim()));

/** Vero se è attivo almeno un filtro, oltre all'ordinamento. */
const filtrato = (nome) => Object.keys(filtri(nome)).some((k) => k !== "sort");

/** Segnala i filtri attivi che non si vedono quando il riquadro è chiuso. */
function contaAltriFiltri() {
	const attivi = Object.keys(filtri("libri")).filter((k) => k !== "sort" && k !== "text").length;
	$("altri-filtri").textContent = attivi ? t("Altri filtri (attivi: {0})", attivi) : t("Altri filtri");
}

/** Legge dal server la pagina richiesta di "libri" o "utenti". */
async function caricaElenco(nome, pagina = elenchi[nome].pagina) {
	const esito = await ultima(nome, () =>
		api[nome].cerca({ ...filtri(nome), page: pagina, size: PER_PAGINA[nome] }));
	if (!esito) return;
	const { number, totalPages, totalElements } = esito.page;
	// l'ultima pagina può sparire dopo un'eliminazione
	if (number > 0 && number >= totalPages) return caricaElenco(nome, Math.max(totalPages - 1, 0));
	elenchi[nome] = { righe: esito.content, pagina: number, pagine: totalPages, totale: totalElements };
	disegnaElenco(nome);
}

/** Dati di un utente con le modifiche più recenti del suo storico. */
async function leggiUtente(email) {
	const [utente, storico] = await Promise.all([api.utenti.trova(email), api.utenti.storico(email, 0)]);
	return { ...utente, storico };
}

/** Rilegge dal server la scheda aperta. */
async function caricaScheda(nome) {
	const scelto = aperto[nome];
	const dati = await ultima("scheda-" + nome, async () => {
		if (!scelto) return null;
		try {
			return nome === "libro"
				? await api.libri.trova(scelto.titolo, scelto.isbn)
				: await leggiUtente(scelto.email);
		} catch (e) {
			if (e.stato === 404) return null; // eliminato
			throw e;
		}
	});
	if (dati === undefined) return;
	if (!dati) aperto[nome] = null;
	if (nome === "libro") mostraLibro(dati);
	else mostraUtente(dati);
}

/** Rilegge tutto dal server e ridisegna la pagina. */
const aggiorna = () => Promise.all([
	caricaElenco("libri"), caricaElenco("utenti"), caricaScheda("libro"), caricaScheda("utente"), caricaStatistiche(),
]);

function disegnaElenco(nome) {
	const { pagina, pagine, totale } = elenchi[nome];
	if (nome === "libri") {
		disegnaLibri();
		contaAltriFiltri();
	} else {
		disegnaUtenti();
	}

	$("conteggio-" + nome).textContent = nome === "libri"
		? t(filtrato(nome) ? "Libri trovati: {0}" : "Libri: {0}", totale)
		: t(filtrato(nome) ? "Utenti trovati: {0}" : "Utenti: {0}", totale);

	const vai = (testo, nuova, attivo) => {
		const b = bottone(testo, () => prova(() => caricaElenco(nome, nuova)));
		b.disabled = !attivo;
		return b;
	};
	$("pagine-" + nome).hidden = pagine < 2;
	$("pagine-" + nome).replaceChildren(
		vai(t("Precedente"), pagina - 1, pagina > 0),
		el("span", { textContent: t("Pagina {0} di {1}", pagina + 1, pagine) }),
		vai(t("Successiva"), pagina + 1, pagina + 1 < pagine));
}

/** Esegue la funzione solo quando si smette di scrivere. */
function conCalma(funzione) {
	let timer;
	return (...argomenti) => {
		clearTimeout(timer);
		timer = setTimeout(() => funzione(...argomenti), 250);
	};
}

for (const nome of ["libri", "utenti"]) {
	const cerca = conCalma(() => prova(() => caricaElenco(nome, 0)));
	$("filtri-" + nome).oninput = cerca;
	$("filtri-" + nome).onreset = cerca;
	$("filtri-" + nome).onsubmit = (evento) => evento.preventDefault();
}

/** Scarica in CSV tutti i risultati della ricerca, anche quelli delle altre pagine. */
async function esporta(nome) {
	const file = await api[nome].esporta(filtri(nome));
	const link = el("a", { href: URL.createObjectURL(file), download: nome + ".csv" });
	link.click();
	setTimeout(() => URL.revokeObjectURL(link.href), 10000);
	avvisa(t(filtrato(nome) ? "File {0} scaricato, solo con i risultati della ricerca" : "File {0} scaricato",
		nome + ".csv"));
}

for (const nome of ["libri", "utenti"]) {
	$("esporta-" + nome).onclick = () => prova(() => esporta(nome));
}

/** Colore della copertina: sempre lo stesso per la stessa tipologia. */
function colore(tipologia = "") {
	let n = 0;
	for (const c of tipologia.toLowerCase()) n = (n * 31 + c.charCodeAt(0)) >>> 0;
	return "copertina-" + (n % 6);
}

// ------------------------------------------------------- FINESTRA --------------------------------------------------------

const CAMPI_LIBRO = [
	{ nome: "title", etichetta: "Titolo" },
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
		const label = el("label", {}, t(etichetta), input);
		if (suggerimenti) {
			const elenco = el("datalist", { id: "suggerimenti-" + nome });
			input.setAttribute("list", elenco.id);
			label.append(elenco);
			// se i suggerimenti non arrivano, il campo si può compilare lo stesso
			const suggerisci = async () => {
				const voci = await ultima("suggerimenti", () => suggerimenti(input.value.trim())).catch(() => []);
				if (voci) elenco.replaceChildren(...voci.map((v) => el("option", v)));
			};
			input.addEventListener("input", conCalma(suggerisci));
			suggerisci();
		}
		return label;
	});
	$("finestra-campi").append(el("fieldset", {}, ...campi));
}

/** Elenco di caselle da spuntare; la prima seleziona o deseleziona tutte le altre. */
function elencoScelte(scelte) {
	const casella = (valore, testo, nota) => el("label", {},
		el("input", { type: "checkbox", value: valore }),
		el("span", { textContent: testo }),
		nota ? el("span", { className: "nota", textContent: nota }) : null);

	const righe = scelte.map((s) => casella(s.valore, s.testo, s.nota));
	const caselle = righe.map((r) => r.querySelector("input"));
	const tutte = casella("", t("Seleziona tutti"));
	const capo = tutte.querySelector("input");
	capo.onchange = () => caselle.forEach((c) => (c.checked = capo.checked));
	for (const c of caselle) {
		c.name = "scelta";
		c.onchange = () => (capo.checked = caselle.every((x) => x.checked));
	}
	return el("fieldset", { className: "scelte" }, tutte, ...righe);
}

/**
 * Apre la finestra. "conferma" riceve i valori e può lanciare un errore.
 * Se "altro" è presente si possono compilare più gruppi di campi, e riceve un elenco;
 * con "scelte" riceve i valori delle caselle spuntate.
 */
function apriFinestra({ titolo, testo = "", campi = [], scelte, pulsante, pericolo = false, altro, conferma }) {
	$("finestra-titolo").textContent = titolo;
	$("finestra-testo").textContent = testo;
	$("finestra-errore").textContent = "";
	$("finestra-conferma").textContent = pulsante;
	$("finestra-conferma").classList.toggle("pericolo", pericolo);
	$("finestra-aggiungi").hidden = !altro;
	$("finestra-aggiungi").textContent = altro || "";
	$("finestra-campi").replaceChildren();
	gruppo = campi;
	if (campi.length) aggiungiGruppo();
	if (scelte) $("finestra-campi").append(elencoScelte(scelte));

	invio = () => {
		if (scelte) {
			const spuntate = [...$("finestra-campi").querySelectorAll("[name=scelta]:checked")].map((c) => c.value);
			if (!spuntate.length) throw new Error(t("Seleziona almeno un elemento."));
			return conferma(spuntate);
		}
		const valori = [...$("finestra-campi").children].map((f) =>
			Object.fromEntries([...f.querySelectorAll("input")].map((i) => [i.name, i.value.trim()])));
		return conferma(altro ? valori : valori[0]);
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

const NON_VENDUTO = ["Non venduto", "Not sold"]; // testo del server per un libro disponibile, nelle due lingue
const proprietario = (l) => (NON_VENDUTO.includes(l.proprietario) ? null : l.proprietario);

function disegnaLibri() {
	const { righe } = elenchi.libri;
	$("scaffale").replaceChildren(...righe.map((l) => {
		const dorso = bottone("", () => apriLibro(l), "dorso " + colore(l.tipologia));
		dorso.title = l.titolo + ", " + l.autore;
		if (l.identificativoIsbn === aperto.libro?.isbn) dorso.setAttribute("aria-current", "true");
		dorso.append(el("span", { textContent: l.titolo }));
		return dorso;
	}));
	if (!righe.length) {
		$("scaffale").append(el("p", {
			textContent: filtrato("libri")
				? t("Nessun libro corrisponde alla ricerca.") : t("Lo scaffale è vuoto. Crea il primo libro."),
		}));
	}
}

const scegliLibro = (l) => (aperto.libro = { titolo: l.titolo, isbn: l.identificativoIsbn });

function apriLibro(l) {
	scegliLibro(l);
	location.hash = "libri";
	disegnaLibri();
	prova(() => caricaScheda("libro"));
}

function mostraLibro(l) {
	if (!l) {
		$("dettaglio-libro").replaceChildren(
			el("p", { className: "vuoto", textContent: t("Scegli un libro dallo scaffale per vederne i dettagli.") }));
		return;
	}
	const chi = proprietario(l);
	const dato = (nome, valore) => el("div", {}, el("dt", { textContent: nome }), el("dd", {}, valore));

	$("dettaglio-libro").replaceChildren(
		el("div", { className: "copertina " + colore(l.tipologia) },
			el("strong", { textContent: l.titolo }), el("span", { textContent: l.autore })),
		el("div", { className: "scheda" },
			el("h2", { textContent: l.titolo }),
			el("dl", {},
				dato(t("Autore"), l.autore), dato(t("Tipologia"), l.tipologia), dato(t("Lingua"), l.linguaggio),
				dato(t("Prezzo"), formati.prezzo.format(l.costo)), dato("ISBN", l.identificativoIsbn),
				dato(t("Stato"), chi
					? el("span", {}, t("Assegnato a "), bottone(chi, () => apriUtente(chi), "collegamento"))
					: t("Disponibile"))),
			el("div", { className: "azioni" },
				chi
					? bottone(t("Segna come restituito"), () => prova(() => restituisci(chi, l)), "principale")
					: bottone(t("Assegna a un utente"), () => finestraAssegna(l), "principale"),
				chi ? bottone(t("Passa a un altro utente"), () => finestraPassa(chi, l)) : null,
				bottone(t("Modifica"), () => finestraModificaLibro(l)),
				bottone(t("Elimina"), () => finestraEliminaLibro(l), "pericolo")))
	);
}

function finestraAssegna(l) {
	apriFinestra({
		titolo: t("Assegna «{0}»", l.titolo),
		campi: [{
			nome: "email", etichetta: "Email dell'utente", type: "email",
			suggerimenti: async (text) => (await api.utenti.cerca({ text, size: 20 })).content
				.map((u) => ({ value: u.email, label: u.name + " " + u.surname })),
		}],
		pulsante: t("Assegna"),
		conferma: async ({ email }) => {
			await api.utenti.assegna(email, l.titolo, l.identificativoIsbn);
			avvisa(t("Libro assegnato a {0}", email));
		},
	});
}

/** Il libro cambia proprietario senza tornare disponibile. */
function finestraPassa(chi, l) {
	apriFinestra({
		titolo: t("Passa «{0}»", l.titolo),
		testo: t("Ora è di {0}. Chi lo riceve non può avere più di {1} libri.", chi, MAX_LIBRI),
		campi: [{
			nome: "email", etichetta: "Email di chi lo riceve", type: "email",
			suggerimenti: async (text) => (await api.utenti.cerca({ text, size: 20 })).content
				.filter((u) => u.email !== chi)
				.map((u) => ({
					value: u.email,
					label: t("{0}, libri: {1}", u.name + " " + u.surname, (u.booksInPossession || []).length),
				})),
		}],
		pulsante: t("Passa il libro"),
		conferma: async ({ email }) => {
			await api.utenti.passa(chi, email, l.identificativoIsbn);
			avvisa(t("«{0}» passato a {1}", l.titolo, email));
		},
	});
}

async function restituisci(email, l) {
	await api.utenti.restituisci(email, l.titolo);
	avvisa(t("«{0}» restituito", l.titolo));
	await aggiorna();
}

function finestraModificaLibro(l) {
	const vecchi = {
		title: l.titolo, type: l.tipologia, author: l.autore, language: l.linguaggio,
		price: l.costo, isbn: l.identificativoIsbn,
	};
	apriFinestra({
		titolo: t("Modifica libro"),
		campi: [...CAMPI_LIBRO, { nome: "isbn", etichetta: "ISBN" }].map((c) => ({ ...c, value: vecchi[c.nome] ?? "" })),
		pulsante: t("Salva"),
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
			scegliLibro(aggiornato);
			avvisa(t("Libro modificato"));
		},
	});
}

function finestraEliminaLibro(l) {
	apriFinestra({
		titolo: t("Eliminare «{0}»?", l.titolo),
		testo: t("Il libro verrà cancellato dal database. L'operazione non si può annullare."),
		pulsante: t("Elimina"),
		pericolo: true,
		conferma: async () => {
			await api.libri.elimina(l.identificativoIsbn);
			avvisa(t("Libro eliminato"));
		},
	});
}

$("nuovo-libro").onclick = () => apriFinestra({
	titolo: t("Nuovo libro"),
	campi: CAMPI_LIBRO,
	pulsante: t("Crea libro"),
	conferma: async (valori) => {
		scegliLibro(await api.libri.crea(valori));
		avvisa(t("Libro creato"));
	},
});

$("nuovi-libri").onclick = () => apriFinestra({
	titolo: t("Aggiungi più libri"),
	testo: t("Se un libro non è valido, non ne viene salvato nessuno."),
	campi: CAMPI_LIBRO,
	pulsante: t("Crea libri"),
	altro: t("Aggiungi un altro libro"),
	conferma: async (righe) => {
		await api.libri.creaLista(righe.map((r) => ({
			titolo: r.title, tipologia: r.type, autore: r.author, linguaggio: r.language, costo: r.price,
		})));
		avvisa(t("Libri creati: {0}", righe.length));
	},
});

$("elimina-libri").onclick = () => finestraEliminaElenco({
	titolo: t("Elimina più libri"),
	testo: t("I libri scelti verranno cancellati dal database. L'operazione non si può annullare."),
	scelte: elenchi.libri.righe.map((l) => ({
		valore: l.identificativoIsbn, testo: l.titolo,
		nota: proprietario(l) ? t("{0}, assegnato a {1}", l.autore, proprietario(l)) : l.autore,
	})),
	elimina: api.libri.eliminaLista,
});

/** Le scelte sono quelle della pagina visibile: ricerca e filtri servono a trovare che cosa eliminare. */
function finestraEliminaElenco({ titolo, testo, scelte, elimina }) {
	if (!scelte.length) {
		avvisa(t("Non c'è nulla da eliminare in questa pagina."), true);
		return;
	}
	apriFinestra({
		titolo, scelte,
		testo: testo + " " + t("Qui trovi solo gli elementi della pagina che stai guardando."),
		pulsante: t("Elimina selezionati"),
		pericolo: true,
		conferma: async (valori) => avvisa(await elimina(valori)),
	});
}

// -------------------------------------------------------- UTENTI ---------------------------------------------------------

function disegnaUtenti() {
	const { righe } = elenchi.utenti;
	$("elenco-utenti").replaceChildren(...righe.map((u) => {
		const riga = bottone("", () => apriUtente(u.email), "riga");
		if (u.email === aperto.utente?.email) riga.setAttribute("aria-current", "true");
		riga.append(el("strong", { textContent: u.name + " " + u.surname }), el("span", { textContent: u.email }));
		return riga;
	}));
	if (!righe.length) {
		$("elenco-utenti").append(el("p", {
			textContent: filtrato("utenti") ? t("Nessun utente corrisponde alla ricerca.") : t("Nessun utente registrato."),
		}));
	}
}

function apriUtente(email) {
	aperto.utente = { email };
	location.hash = "utenti";
	disegnaUtenti();
	prova(() => caricaScheda("utente"));
}

function mostraUtente(u) {
	if (!u) {
		$("dettaglio-utente").replaceChildren(
			el("p", { className: "vuoto", textContent: t("Scegli un utente dall'elenco per vederne i libri.") }));
		return;
	}
	const suoi = u.booksInPossession || [];
	const posti = suoi.map((l) => el("li", {},
		bottone(l.titolo, () => apriLibro(l), "collegamento"),
		el("span", { textContent: l.autore }),
		el("div", { className: "azioni" },
			bottone(t("Passa"), () => finestraPassa(u.email, l)),
			bottone(t("Restituisci"), () => prova(() => restituisci(u.email, l))))));
	for (let i = suoi.length; i < MAX_LIBRI; i++) {
		posti.push(el("li", { className: "libero", textContent: t("Posto libero") }));
	}

	$("dettaglio-utente").replaceChildren(
		el("div", { className: "scheda tessera" },
			el("h2", { textContent: u.name + " " + u.surname }),
			el("p", { textContent: u.email }),
			el("h3", { textContent: t("Libri in possesso: {0} su {1}", suoi.length, MAX_LIBRI) }),
			el("ol", {}, ...posti),
			el("div", { className: "azioni" },
				suoi.length < MAX_LIBRI ? bottone(t("Assegna un libro"), () => finestraAssegnaA(u), "principale") : null,
				suoi.length ? bottone(t("Restituisci tutti i libri"), () => finestraRestituisciTutti(u)) : null,
				bottone(t("Modifica"), () => finestraModificaUtente(u)),
				bottone(t("Elimina"), () => finestraEliminaUtente(u), "pericolo")),
			sezioneStorico(u))
	);
}

/** Modifiche dell'utente dalla più recente; le più vecchie si caricano solo se richieste. */
function sezioneStorico({ email, storico }) {
	const elenco = el("ol");
	let prossima = 0;
	const altre = bottone(t("Mostra le precedenti"), () => prova(async () => {
		altre.disabled = true;
		try {
			aggiungi(await api.utenti.storico(email, prossima));
		} finally {
			altre.disabled = false;
		}
	}));
	const aggiungi = ({ content, page }) => {
		elenco.append(...content.map((voce) => el("li", {},
			el("span", { textContent: voce.descrizione }),
			el("time", { dateTime: voce.data, textContent: formati.dataOra.format(new Date(voce.data)) }))));
		prossima = page.number + 1;
		altre.hidden = prossima >= page.totalPages;
	};
	aggiungi(storico);

	return el("div", { className: "storico" },
		el("h3", { textContent: t("Storico") }),
		elenco.childElementCount ? elenco : el("p", { textContent: t("Nessuna modifica registrata finora.") }),
		altre);
}

function finestraAssegnaA(u) {
	let liberi = [];
	apriFinestra({
		titolo: t("Assegna un libro a {0}", u.name),
		campi: [
			{
				nome: "isbn", etichetta: "ISBN (scrivi il titolo per cercarlo)",
				suggerimenti: async (text) => {
					liberi = (await api.libri.cerca({ text, available: true, size: 20 })).content;
					return liberi.map((l) => ({ value: l.identificativoIsbn, label: l.titolo + ", " + l.autore }));
				},
				// se l'ISBN è di un libro disponibile, il titolo si compila da solo
				oninput: (evento) => {
					const l = liberi.find((x) => x.identificativoIsbn === evento.target.value.trim());
					if (l) $("finestra-campi").querySelector("[name=titolo]").value = l.titolo;
				},
			},
			{ nome: "titolo", etichetta: "Titolo" },
		],
		pulsante: t("Assegna"),
		conferma: async ({ isbn, titolo }) => {
			await api.utenti.assegna(u.email, titolo, isbn);
			avvisa(t("Libro assegnato"));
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
		titolo: t("Modifica utente"),
		campi: CAMPI_UTENTE.map((c) => ({ ...c, value: vecchi[c.nome] ?? "" })),
		pulsante: t("Salva"),
		conferma: async (nuovi) => {
			const c = modificati(nuovi, vecchi);
			if (!Object.keys(c).length) return;
			const aggiornato = await api.utenti.modifica(u.email, { name: c.nome, surname: c.cognome, email: c.email });
			aperto.utente = { email: aggiornato.email };
			avvisa(t("Utente modificato"));
		},
	});
}

function finestraRestituisciTutti(u) {
	apriFinestra({
		titolo: t("Restituire tutti i libri di {0}?", u.name + " " + u.surname),
		testo: t("Torneranno disponibili: {0}. Nome, cognome ed email non cambiano.",
			u.booksInPossession.map((l) => t("«{0}»", l.titolo)).join(", ")),
		pulsante: t("Restituisci tutti"),
		conferma: async () => {
			await api.utenti.restituisciTutti(u.email);
			avvisa(t("Libri restituiti"));
		},
	});
}

function finestraEliminaUtente(u) {
	apriFinestra({
		titolo: t("Eliminare {0}?", u.name + " " + u.surname),
		testo: t("I libri in suo possesso torneranno disponibili. L'operazione non si può annullare."),
		pulsante: t("Elimina"),
		pericolo: true,
		conferma: async () => {
			await api.utenti.elimina(u.email);
			avvisa(t("Utente eliminato"));
		},
	});
}

$("nuovo-utente").onclick = () => apriFinestra({
	titolo: t("Nuovo utente"),
	campi: CAMPI_UTENTE,
	pulsante: t("Registra"),
	conferma: async (valori) => {
		aperto.utente = { email: (await api.utenti.crea(valori)).email };
		avvisa(t("Utente registrato"));
	},
});

$("nuovi-utenti").onclick = () => apriFinestra({
	titolo: t("Aggiungi più utenti"),
	testo: t("Se un utente non è valido, non ne viene salvato nessuno."),
	campi: CAMPI_UTENTE,
	pulsante: t("Registra utenti"),
	altro: t("Aggiungi un altro utente"),
	conferma: async (righe) => {
		avvisa(await api.utenti.creaLista(righe.map((r) => ({ name: r.nome, surname: r.cognome, email: r.email }))));
	},
});

$("elimina-utenti").onclick = () => finestraEliminaElenco({
	titolo: t("Elimina più utenti"),
	testo: t("I libri in loro possesso torneranno disponibili. L'operazione non si può annullare."),
	scelte: elenchi.utenti.righe.map((u) => ({
		valore: u.email, testo: u.name + " " + u.surname,
		nota: t("{0}, libri: {1}", u.email, (u.booksInPossession || []).length),
	})),
	elimina: api.utenti.eliminaLista,
});

// ------------------------------------------------------ STATISTICHE -----------------------------------------------------

async function caricaStatistiche() {
	const dati = await ultima("statistiche", api.statistiche);
	if (dati) disegnaStatistiche(dati);
}

function disegnaStatistiche({ libri, utenti }) {
	const { prezzo, intero } = formati;
	const numero = (nome, valore, nota) => el("div", {},
		el("dt", { textContent: nome }),
		el("dd", { textContent: valore }),
		nota ? el("dd", { className: "nota", textContent: nota }) : null);

	$("numeri").replaceChildren(
		numero(t("Libri"), intero.format(libri.totale),
			t("{0} assegnati, {1} disponibili", intero.format(libri.assegnati), intero.format(libri.disponibili))),
		numero(t("Utenti"), intero.format(utenti.totale),
			t("{0} con almeno un libro", intero.format(utenti.conLibri))),
		numero(t("Prezzo medio"), prezzo.format(libri.prezzoMedio),
			t("da {0} a {1}", prezzo.format(libri.prezzoMinimo), prezzo.format(libri.prezzoMassimo))),
		numero(t("Valore totale"), prezzo.format(libri.valoreTotale)));

	$("classifiche").replaceChildren(
		classifica(t("Libri per autore"), libri.perAutore, libri.totale),
		classifica(t("Libri per tipologia"), libri.perTipologia, libri.totale),
		classifica(t("Libri per lingua"), libri.perLingua, libri.totale));
}

/** Barre orizzontali in ordine decrescente, con il valore scritto accanto. */
function classifica(titolo, voci, totale) {
	const { intero, percentuale } = formati;
	const massimo = Math.max(...voci.map((v) => v.totale));
	const altri = totale - voci.reduce((somma, v) => somma + v.totale, 0);
	return el("div", {},
		el("h3", { textContent: titolo }),
		voci.length
			? el("ol", {}, ...voci.map((v) => {
				const barra = el("div", { className: "barra" });
				// lascia spazio al numero anche alla barra più lunga
				barra.style.width = (v.totale / massimo) * 85 + "%";
				return el("li", { title: t("{0} dei libri", percentuale.format(v.totale / totale)) },
					el("span", { textContent: v.nome || t("Non indicato") }),
					el("div", { className: "misura" }, barra, el("span", { textContent: intero.format(v.totale) })));
			}))
			: el("p", { textContent: t("Nessun libro da contare.") }),
		altri > 0 ? el("p", { textContent: t("Altri libri fuori classifica: {0}", intero.format(altri)) }) : null);
}

// --------------------------------------------------------- AVVIO ---------------------------------------------------------

function cambiaSezione() {
	const link = [...document.querySelectorAll("header nav a")];
	const scelta = link.some((a) => a.hash === location.hash) ? location.hash : "#libri";
	for (const a of link) {
		$("sezione-" + a.hash.slice(1)).hidden = a.hash !== scelta;
		if (a.hash === scelta) a.setAttribute("aria-current", "page");
		else a.removeAttribute("aria-current");
	}
}

for (const b of document.querySelectorAll("[data-lingua]")) {
	b.onclick = () => {
		localStorage.setItem("lingua", b.dataset.lingua);
		impostaLingua(b.dataset.lingua);
		prova(aggiorna);
	};
}

addEventListener("hashchange", cambiaSezione);
cambiaSezione();
prova(aggiorna);

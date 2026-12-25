package com.library.model.service;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Scrittura dei file CSV nel formato che Excel in italiano apre direttamente:
 * colonne separate da punto e virgola, prezzi con la virgola e testo in UTF-8.
 *
 * @author Viozenium
 * @version 1.0.0
 */
final class CsvUtils {

	/** Segno invisibile a inizio file (BOM): senza, Excel sbaglia le lettere accentate. */
	private static final String BOM = "\uFEFF";

	/** Un testo che inizia così verrebbe eseguito come formula. */
	private static final String FORMULA_START = "=+-@\t\r";

	private CsvUtils() {
	}

	/**
	 * Crea il contenuto di un file CSV.
	 *
	 * @param header nomi delle colonne
	 * @param rows   righe del file, con i valori nello stesso ordine delle colonne
	 * @return testo del file, con la sola intestazione se non ci sono righe
	 * @author Viozenium
	 * @version 1.0.0
	 */
	static String toCsv(List<String> header, List<List<String>> rows) {
		StringBuilder csv = new StringBuilder(BOM).append(line(header));
		rows.forEach(row -> csv.append(line(row)));

		return csv.toString();
	}

	/**
	 * Scrive un prezzo con due decimali e la virgola, es. 12,50.
	 *
	 * @param price prezzo da scrivere
	 * @return prezzo in formato italiano
	 * @author Viozenium
	 * @version 1.0.0
	 */
	static String price(double price) {

		return String.format(Locale.ITALY, "%.2f", price);
	}

	/**
	 * Unisce i valori di una riga.
	 *
	 * @param values valori della riga
	 * @return riga del file, a capo compreso
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private static String line(List<String> values) {

		return values.stream().map(CsvUtils::cell).collect(Collectors.joining(";", "", "\r\n"));
	}

	/**
	 * Prepara un valore: quelli che contengono separatori, virgolette o a capo vanno tra
	 * virgolette, mentre un apostrofo iniziale impedisce che un testo diventi una formula.
	 *
	 * @param value valore da scrivere (può essere null)
	 * @return valore pronto per il file
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private static String cell(String value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		String text = FORMULA_START.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
		boolean quoted = text.chars().anyMatch(c -> c == ';' || c == '"' || c == '\n' || c == '\r');

		return quoted ? '"' + text.replace("\"", "\"\"") + '"' : text;
	}

}

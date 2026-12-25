package com.library.model.service;

import java.util.Locale;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.library.model.exception.SortException;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/**
 * Funzioni comuni alle ricerche di libri e utenti.
 *
 * @author Viozenium
 * @version 1.0.0
 */
final class SearchUtils {

	/** Apostrofo inserito in automatico da Word, telefoni e molti siti. */
	private static final String TYPOGRAPHIC_APOSTROPHE = "\u2019";

	private SearchUtils() {
	}

	/**
	 * Vero se il filtro contiene un testo da cercare.
	 *
	 * @param text valore del filtro
	 * @return false se il filtro è assente o vuoto
	 * @author Viozenium
	 * @version 1.0.0
	 */
	static boolean isPresent(String text) {

		return text != null && !text.isBlank();
	}

	/**
	 * Condizione "il campo contiene il testo", senza distinguere maiuscole e minuscole.
	 * I caratteri % e _ vengono cercati come testo normale; l'apostrofo tipografico (’)
	 * equivale a quello semplice.
	 *
	 * @param cb    costruttore delle condizioni
	 * @param field campo in cui cercare
	 * @param text  testo da cercare
	 * @return condizione da usare nella query
	 * @author Viozenium
	 * @version 1.0.1
	 */
	static Predicate contains(CriteriaBuilder cb, Expression<String> field, String text) {
		String escaped = text.trim().toLowerCase(Locale.ROOT).replace(TYPOGRAPHIC_APOSTROPHE, "'")
				.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");

		Expression<String> normalized = cb.function("replace", String.class, cb.lower(field),
				cb.literal(TYPOGRAPHIC_APOSTROPHE), cb.literal("'"));

		return cb.like(normalized, "%" + escaped + "%", '\\');
	}

	/**
	 * Controlla i campi di ordinamento e aggiunge l'id come ultimo criterio:
	 * così gli elementi con lo stesso valore non si ripetono tra una pagina e l'altra.
	 *
	 * @param pageable pagina richiesta
	 * @param allowed  campi su cui si può ordinare
	 * @return pagina con l'ordinamento completo
	 * @throws SortException se il campo di ordinamento non è ammesso
	 * @author Viozenium
	 * @version 1.0.0
	 */
	static Pageable checkSort(Pageable pageable, Set<String> allowed) {
		for (Sort.Order order : pageable.getSort()) {
			if (!allowed.contains(order.getProperty())) {
				throw new SortException("Non si può ordinare per: " + order.getProperty()
						+ ". Campi ammessi: " + String.join(", ", allowed.stream().sorted().toList()));
			}
		}

		return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
				pageable.getSort().and(Sort.by("id")));
	}

	/**
	 * Richiesta che comprende tutti i risultati, senza dividerli in pagine.
	 *
	 * @param sort ordinamento richiesto
	 * @return pagina unica con tutti i risultati
	 * @author Viozenium
	 * @version 1.0.0
	 */
	static Pageable allResults(Sort sort) {

		return PageRequest.of(0, Integer.MAX_VALUE, sort);
	}

}

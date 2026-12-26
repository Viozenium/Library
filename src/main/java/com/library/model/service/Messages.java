package com.library.model.service;

import java.util.Arrays;
import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * Testi delle risposte nella lingua della richiesta. Le frasi si trovano in
 * messages.properties (italiano) e messages_en.properties (inglese).
 *
 * @author Viozenium
 * @version 1.0.0
 */
public final class Messages {

	/** Raccolta dei testi, usata anche da Spring per i suoi messaggi di errore. */
	public static final MessageSource SOURCE = source();

	private Messages() {
	}

	/**
	 * Restituisce un testo nella lingua della richiesta.
	 *
	 * @param key    nome della voce nei file dei testi
	 * @param values valori da inserire al posto di {0}, {1}...
	 * @return testo completo
	 * @author Viozenium
	 * @version 1.0.0
	 */
	public static String get(String key, Object... values) {
		// i valori si inseriscono come sono: un numero non prende il separatore delle migliaia
		Object[] texts = Arrays.stream(values).map(String::valueOf).toArray();

		return SOURCE.getMessage(key, texts, locale());
	}

	/**
	 * Lingua della richiesta in corso.
	 *
	 * @return lingua richiesta, italiano se il codice non sta rispondendo a una richiesta
	 * @author Viozenium
	 * @version 1.0.0
	 */
	public static Locale locale() {
		LocaleContext request = LocaleContextHolder.getLocaleContext();

		return request == null || request.getLocale() == null ? Locale.ITALIAN : request.getLocale();
	}

	/**
	 * Prepara la lettura dei file dei testi.
	 *
	 * @return raccolta dei testi nelle lingue disponibili
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private static MessageSource source() {
		ResourceBundleMessageSource source = new ResourceBundleMessageSource();
		source.setBasename("messages");
		source.setDefaultEncoding("UTF-8");
		// una lingua non prevista usa l'italiano, non quella del computer
		source.setFallbackToSystemLocale(false);
		// stesse regole di scrittura per tutte le voci, con o senza valori
		source.setAlwaysUseMessageFormat(true);

		return source;
	}

}

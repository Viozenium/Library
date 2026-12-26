package com.library.config;

import java.util.List;
import java.util.Locale;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import com.library.model.service.Messages;

import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;

/**
 * Lingua delle risposte: la sceglie chi invia la richiesta con l'intestazione Accept-Language.
 *
 * @author Viozenium
 * @version 1.0.0
 */
@Configuration
public class LanguageConfig {

	/** Lingue disponibili; la prima si usa quando la richiesta non ne indica una prevista. */
	private static final List<Locale> LANGUAGES = List.of(Locale.ITALIAN, Locale.ENGLISH);

	/**
	 * Ricava la lingua dalla richiesta. Una variante vale come la lingua: en-US usa l'inglese.
	 *
	 * @return componente usato da Spring a ogni richiesta
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Bean
	public LocaleResolver localeResolver() {
		AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
		resolver.setSupportedLocales(LANGUAGES);
		resolver.setDefaultLocale(LANGUAGES.get(0));

		return resolver;
	}

	/**
	 * Fa usare a Spring gli stessi testi per gli errori che gestisce da solo,
	 * es. un parametro mancante.
	 *
	 * @return raccolta dei testi
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Bean
	public MessageSource messageSource() {

		return Messages.SOURCE;
	}

	/**
	 * Aggiunge a ogni operazione di Swagger la scelta della lingua.
	 *
	 * @return modifica applicata alla documentazione
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Bean
	public OperationCustomizer languageParameter() {

		return (operation, method) -> operation.addParametersItem(new HeaderParameter()
				.name(HttpHeaders.ACCEPT_LANGUAGE)
				.description("Lingua della risposta. Se non si sceglie, vale quella del browser")
				.schema(new StringSchema()._enum(LANGUAGES.stream().map(Locale::getLanguage).toList())));
	}

}

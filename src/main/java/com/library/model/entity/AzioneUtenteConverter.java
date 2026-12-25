package com.library.model.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Salva nel database il nome dell'azione come semplice testo. Con {@code @Enumerated} Hibernate
 * scriverebbe nella tabella l'elenco dei valori ammessi, che non si aggiorna da solo:
 * un'azione aggiunta in seguito verrebbe rifiutata.
 *
 * @author Viozenium
 * @version 1.0.0
 */
@Converter
public class AzioneUtenteConverter implements AttributeConverter<AzioneUtente, String> {

	/**
	 * Converte un'azione nel testo da salvare.
	 *
	 * @param action azione da salvare
	 * @return nome dell'azione, null se assente
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	public String convertToDatabaseColumn(AzioneUtente action) {

		return action == null ? null : action.name();
	}

	/**
	 * Converte il testo salvato nell'azione corrispondente.
	 *
	 * @param name nome dell'azione letto dal database
	 * @return azione corrispondente, null se assente
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	public AzioneUtente convertToEntityAttribute(String name) {

		return name == null ? null : AzioneUtente.valueOf(name);
	}

}

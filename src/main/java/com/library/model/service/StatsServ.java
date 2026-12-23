package com.library.model.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.library.model.dto.StatisticheDto;
import com.library.model.repo.BookRepository;
import com.library.model.repo.BookSummary;
import com.library.model.repo.UserRepository;

import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class StatsServ implements StatsServImpl {

	/** Numero massimo di voci in ogni classifica. */
	private static final Pageable TOP = PageRequest.of(0, 10);

	@Autowired
	private BookRepository bookRep;
	@Autowired
	private UserRepository userRep;

	/**
	 * Calcola le statistiche di libri e utenti. I conti li esegue il database,
	 * quindi i dati sono sempre aggiornati e i libri non vengono caricati in memoria.
	 *
	 * @return statistiche del sistema
	 * @author Viozenium
	 * @version 1.0.0
	 */
	@Override
	@Transactional
	public StatisticheDto getStats() {
		BookSummary books = bookRep.summarize();
		long users = userRep.count();

		StatisticheDto stats = new StatisticheDto(
				new StatisticheDto.Libri(
						books.getTotale(), books.getAssegnati(), books.getTotale() - books.getAssegnati(),
						round(books.getPrezzoMedio()), round(books.getPrezzoMinimo()),
						round(books.getPrezzoMassimo()), round(books.getValoreTotale()),
						bookRep.countByAuthor(TOP), bookRep.countByType(TOP), bookRep.countByLanguage(TOP)),
				new StatisticheDto.Utenti(users, books.getUtentiConLibri(), users - books.getUtentiConLibri()));
		log.info("Statistiche calcolate su " + books.getTotale() + " libri e " + users + " utenti");

		return stats;
	}

	/**
	 * Arrotonda un importo al centesimo.
	 *
	 * @param value importo, null se non ci sono libri
	 * @return importo arrotondato, 0 se assente
	 * @author Viozenium
	 * @version 1.0.0
	 */
	private double round(Double value) {

		return value == null ? 0 : BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
	}

}

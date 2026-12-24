package com.library.model.repo;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.library.model.dto.ConteggioDto;
import com.library.model.entity.Book;

import jakarta.persistence.LockModeType;

@Repository
public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {

	// carica i proprietari con una sola query
	@Override
	@EntityGraph(attributePaths = "proprietario")
	List<Book> findAll(Sort sort);

	@Override
	@EntityGraph(attributePaths = "proprietario")
	Page<Book> findAll(Specification<Book> spec, Pageable pageable);

	public Book findByTitoloAndIdentificativoIsbn (String name, String isbnId);
	public Book findByIdentificativoIsbn (String isbnId);

	// blocca la riga fino alla fine della transazione
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Book findWithLockById(Long id);

	boolean existsByTitoloAndTipologiaAndAutoreAndLinguaggio(String titolo, String tipologia, String autore, String linguaggio);

	@Query("select count(b) as totale, count(b.proprietario.id) as assegnati, "
			+ "count(distinct b.proprietario.id) as utentiConLibri, avg(b.costo) as prezzoMedio, "
			+ "min(b.costo) as prezzoMinimo, max(b.costo) as prezzoMassimo, sum(b.costo) as valoreTotale from Book b")
	BookSummary summarize();

	// "Romanzo" e "romanzo" contano come la stessa voce
	@Query("select new com.library.model.dto.ConteggioDto(min(b.autore), count(b)) from Book b "
			+ "group by lower(b.autore) order by count(b) desc, lower(b.autore)")
	List<ConteggioDto> countByAuthor(Pageable pageable);

	@Query("select new com.library.model.dto.ConteggioDto(min(b.tipologia), count(b)) from Book b "
			+ "group by lower(b.tipologia) order by count(b) desc, lower(b.tipologia)")
	List<ConteggioDto> countByType(Pageable pageable);

	@Query("select new com.library.model.dto.ConteggioDto(min(b.linguaggio), count(b)) from Book b "
			+ "group by lower(b.linguaggio) order by count(b) desc, lower(b.linguaggio)")
	List<ConteggioDto> countByLanguage(Pageable pageable);
}

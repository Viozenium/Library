package com.library.model.repo;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.library.model.entity.Book;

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

	boolean existsByTitoloAndTipologiaAndAutoreAndLinguaggio(String titolo, String tipologia, String autore, String linguaggio);
}

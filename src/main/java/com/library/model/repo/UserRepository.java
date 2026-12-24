package com.library.model.repo;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import com.library.model.entity.User;

import jakarta.persistence.LockModeType;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
	
	// carica i libri in possesso con una sola query
	@Override
	@EntityGraph(attributePaths = "booksInPossession")
	List<User> findAll(Sort sort);

	public User findByEmail(String email);

	// blocca la riga fino alla fine della transazione
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	User findWithLockByEmail(String email);
	
	boolean existsByEmail(String email);
}

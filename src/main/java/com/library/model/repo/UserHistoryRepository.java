package com.library.model.repo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.library.model.entity.User;
import com.library.model.entity.UserHistory;

@Repository
public interface UserHistoryRepository extends JpaRepository<UserHistory, Long> {

	// dalla voce più recente; l'altro utente si carica con la stessa query
	@EntityGraph(attributePaths = "altroUtente")
	Page<UserHistory> findByUtenteOrderByIdDesc(User utente, Pageable pageable);

}

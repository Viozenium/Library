package com.library.model.service;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.library.model.dto.StoricoDto;
import com.library.model.dto.UserDtoIn;
import com.library.model.dto.UserDtoOut;
import com.library.model.dto.UserFiltro;

public interface UserServImpl {
	
	public String removeUser(String email);

	public int removeUsers(List<String> emails);
	
	public UserDtoOut bookAssignment(String email, String title, String isbn);

	public UserDtoOut transferBook(String fromEmail, String toEmail, String isbn);
	
	public UserDtoOut removeBook(String email, String bookName);

	public UserDtoOut resetUser(String email);
		
	public UserDtoOut modifyUserParams(String name, String surname, String email);

	public UserDtoOut modifyUserJson(String email, UserDtoIn uDtoIn);

	public List<UserDtoOut> findAllUsers();

	public Page<UserDtoOut> searchUsers(UserFiltro filter, Pageable pageable);

	public String exportUsers(UserFiltro filter, Sort sort);

	public UserDtoOut findUser(String email);

	public Page<StoricoDto> findHistory(String email, int page, int size);

	public UserDtoIn createDtoin(String name, String surname, String email);

	public int createListUserJson(List<UserDtoIn> newUsers);

}

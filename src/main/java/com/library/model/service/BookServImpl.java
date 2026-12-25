package com.library.model.service;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.library.model.dto.LibroDtoIn;
import com.library.model.dto.LibroDtoOut;
import com.library.model.dto.LibroFiltro;
import com.library.model.entity.Book;
import com.library.model.entity.User;

public interface BookServImpl {

	public void deleteBook(String isbn);

	public int deleteBooks(List<String> isbnList);
	
	public void createListBookJson(List<LibroDtoIn> newBooks);
	
	public LibroDtoOut removeBookDto (User user, String title, String isbnId);
	
	public LibroDtoOut setUserDto (User user, String title, String isbnId);

	public LibroDtoOut transferBookDto (User from, User to, String isbnId);

	public List<LibroDtoOut> findAllBooks();

	public Page<LibroDtoOut> searchBooks(LibroFiltro filter, Pageable pageable);

	public String exportBooks(LibroFiltro filter, Sort sort);

	public LibroDtoOut findBook(String title, String isbnId);

	public LibroDtoOut modifyBookJson(String isbnId, LibroDtoIn updatedBook);

	public LibroDtoOut modifyBookParam(String isbnId, String title, String type, String author, String language, Double price);

	public LibroDtoIn createDtoInParam(String title, String type, String author, String language, double price);
	
	public LibroDtoOut libroDtoOut(Book b);

}

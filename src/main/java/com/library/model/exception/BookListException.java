package com.library.model.exception;

public class BookListException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public BookListException() {
		super();
	}

	public BookListException(String message) {
		super(message);
	}

	public BookListException(String message, Throwable cause) {
		super(message, cause);
	}

	public BookListException(Throwable cause) {
		super(cause);
	}

}

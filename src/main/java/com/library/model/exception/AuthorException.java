package com.library.model.exception;

public class AuthorException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public AuthorException() {
		super();
	}

	public AuthorException(String message) {
		super(message);
	}

	public AuthorException(String message, Throwable cause) {
		super(message, cause);
	}

	public AuthorException(Throwable cause) {
		super(cause);
	}

}

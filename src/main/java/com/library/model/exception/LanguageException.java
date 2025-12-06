package com.library.model.exception;

public class LanguageException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public LanguageException() {
		super();
	}

	public LanguageException(String message) {
		super(message);
	}

	public LanguageException(String message, Throwable cause) {
		super(message, cause);
	}

	public LanguageException(Throwable cause) {
		super(cause);
	}

}

package com.library.model.exception;

public class IsbnException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public IsbnException() {
		super();
	}

	public IsbnException(String message) {
		super(message);
	}

	public IsbnException(String message, Throwable cause) {
		super(message, cause);
	}

	public IsbnException(Throwable cause) {
		super(cause);
	}

}

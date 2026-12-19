package com.library.model.exception;

public class BookAlreadyAssignedException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public BookAlreadyAssignedException() {
		super();
	}

	public BookAlreadyAssignedException(String message) {
		super(message);
	}

	public BookAlreadyAssignedException(String message, Throwable cause) {
		super(message, cause);
	}

	public BookAlreadyAssignedException(Throwable cause) {
		super(cause);
	}

}

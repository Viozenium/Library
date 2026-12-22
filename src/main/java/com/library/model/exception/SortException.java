package com.library.model.exception;

public class SortException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public SortException() {
		super();
	}

	public SortException(String message) {
		super(message);
	}

	public SortException(String message, Throwable cause) {
		super(message, cause);
	}

	public SortException(Throwable cause) {
		super(cause);
	}

}

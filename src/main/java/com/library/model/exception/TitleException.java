package com.library.model.exception;

public class TitleException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public TitleException() {
		super();
	}

	public TitleException(String message) {
		super(message);
	}

	public TitleException(String message, Throwable cause) {
		super(message, cause);
	}

	public TitleException(Throwable cause) {
		super(cause);
	}

}

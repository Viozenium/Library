package com.library.model.exception;

public class TypeException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public TypeException() {
		super();
	}

	public TypeException(String message) {
		super(message);
	}

	public TypeException(String message, Throwable cause) {
		super(message, cause);
	}

	public TypeException(Throwable cause) {
		super(cause);
	}

}

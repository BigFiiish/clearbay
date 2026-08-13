package dev.clearbay.job;

public class TransientJobException extends RuntimeException {

	public TransientJobException(String message) {
		super(message);
	}
}

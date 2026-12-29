package com.terrawatch.ml;

/** The Python service is down, slow or broken. Trying again later can help. */
public class MlUnavailableException extends RuntimeException {

	MlUnavailableException(Throwable cause) {
		super("The ML service gave no usable answer: " + cause.getMessage(), cause);
	}

}

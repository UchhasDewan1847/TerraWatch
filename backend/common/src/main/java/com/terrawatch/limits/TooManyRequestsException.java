package com.terrawatch.limits;

import java.time.Duration;

/** Becomes status 429, which tells the caller when to try again. */
public class TooManyRequestsException extends RuntimeException {

	private final Duration retryAfter;

	TooManyRequestsException(Duration retryAfter) {
		super("Too many attempts. Try again in " + describe(retryAfter));
		this.retryAfter = retryAfter;
	}

	public Duration getRetryAfter() {
		return this.retryAfter;
	}

	private static String describe(Duration duration) {
		long seconds = duration.toSeconds();
		if (seconds < 60) {
			return seconds + ((seconds == 1) ? " second" : " seconds");
		}
		long minutes = (seconds + 59) / 60;
		return minutes + ((minutes == 1) ? " minute" : " minutes");
	}

}

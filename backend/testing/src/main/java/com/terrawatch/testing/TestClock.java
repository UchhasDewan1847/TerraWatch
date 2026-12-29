package com.terrawatch.testing;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock that stands still until a test moves it, so tests never have to wait. */
public class TestClock extends Clock {

	private volatile Instant now;

	public TestClock() {
		reset();
	}

	public void reset() {
		// Whole milliseconds, because PostgreSQL stores less detail than Java
		this.now = Instant.ofEpochMilli(System.currentTimeMillis());
	}

	public void advance(Duration duration) {
		this.now = this.now.plus(duration);
	}

	@Override
	public Instant instant() {
		return this.now;
	}

	@Override
	public ZoneId getZone() {
		return ZoneOffset.UTC;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		return this;
	}

}

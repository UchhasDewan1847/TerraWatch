package com.terrawatch.outbox;

import java.time.Clock;
import java.time.ZoneOffset;

import com.terrawatch.messages.Traces;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores outgoing messages in the same transaction as the change that caused them. A
 * message is therefore never lost, and never sent for a change that was rolled back.
 */
@Service
public class Outbox {

	private final JdbcClient jdbc;

	private final JsonMapper json;

	private final Clock clock;

	private final Traces traces;

	Outbox(JdbcClient jdbc, JsonMapper json, Clock clock, Traces traces) {
		this.jdbc = jdbc;
		this.json = json;
		this.clock = clock;
		this.traces = traces;
	}

	/** Fails outside a transaction, because the guarantee would be lost. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void add(String type, Object payload) {
		this.jdbc.sql("insert into outbox_event (type, payload, created_at, trace) values (?, ?, ?, ?)")
			.params(type, this.json.writeValueAsString(payload), this.clock.instant().atOffset(ZoneOffset.UTC),
					this.traces.current())
			.update();
	}

}

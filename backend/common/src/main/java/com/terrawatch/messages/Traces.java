package com.terrawatch.messages;

import java.util.HashMap;
import java.util.Map;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;

import org.springframework.stereotype.Component;

/**
 * Lets a trace wait in the database. Normally a trace follows a message by itself, but a
 * message from the outbox is sent later, by a job that knows nothing about the request.
 */
@Component
public class Traces {

	private static final String HEADER = "traceparent";

	private final Tracer tracer;

	private final Propagator propagator;

	Traces(Tracer tracer, Propagator propagator) {
		this.tracer = tracer;
		this.propagator = propagator;
	}

	/** The current place in the current trace, or null if there is none. */
	public String current() {
		TraceContext context = this.tracer.currentTraceContext().context();
		if (context == null) {
			return null;
		}
		Map<String, String> headers = new HashMap<>();
		this.propagator.inject(context, headers, Map::put);
		return headers.get(HEADER);
	}

	/** Does the work as part of an earlier trace. */
	public void continueFrom(String trace, String name, Runnable work) {
		if (trace == null) {
			work.run();
			return;
		}
		Span span = this.propagator.extract(Map.of(HEADER, trace), Map::get).name(name).start();
		try (Tracer.SpanInScope scope = this.tracer.withSpan(span)) {
			work.run();
		}
		finally {
			span.end();
		}
	}

}

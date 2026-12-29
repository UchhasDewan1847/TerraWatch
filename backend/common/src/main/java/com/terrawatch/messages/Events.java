package com.terrawatch.messages;

/**
 * The names under which services send messages to each other. Senders do not know who
 * listens. A service that is down finds its messages waiting in its queue.
 */
public final class Events {

	/** The RabbitMQ exchange that receives every message. */
	public static final String EXCHANGE = "terrawatch.events";

	/** News for open browsers. Goes to every copy of the notification service. */
	public static final String LIVE_EXCHANGE = "terrawatch.live";

	/** An alert opened, or a newer forecast changed what it says. See {@link AlertFacts}. */
	public static final String ALERT_CHANGED = "alert.changed";

	/** A person must be told about an alert. See {@link AlertNotification}. */
	public static final String ALERT_NOTIFICATION = "alert.notification";

	/** Some sites need a forecast now. See {@link WeatherWanted}. */
	public static final String WEATHER_WANTED = "weather.wanted";

	/** A new forecast for one site. See {@link WeatherReceived}. */
	public static final String WEATHER_RECEIVED = "weather.received";

	/** Something for the audit log happened outside core. See {@link AuditEntry}. */
	public static final String AUDIT = "audit.recorded";

	private Events() {
	}

}

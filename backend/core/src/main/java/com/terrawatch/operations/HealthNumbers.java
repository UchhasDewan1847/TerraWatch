package com.terrawatch.operations;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Answers "are people being warned?". A service can be up and fast while forecasts are
 * hours old, and no general number would show that.
 * <p>
 * Reads tables of several modules on purpose: only for watching, never for decisions.
 * Every copy of this service reports the same values, so use the maximum and not the sum.
 */
@Component
class HealthNumbers implements MeterBinder {

	private final JdbcClient jdbc;

	HealthNumbers(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void bindTo(MeterRegistry registry) {
		seconds(registry, "terrawatch.forecast.age", "Age of the oldest forecast of any site", """
				select coalesce(max(extract(epoch from now() - newest)), 0) from
				(select max(updated_at) as newest from risk_forecast group by site_id) forecast""");
		gauge(registry, "terrawatch.sites.without.forecast", "Sites that never got a forecast", """
				select count(*) from site where not exists
				(select 1 from risk_forecast where site_id = site.id)""").register(registry);
		seconds(registry, "terrawatch.outbox.age", "How long the oldest message has been waiting", """
				select coalesce(max(extract(epoch from now() - created_at)), 0) from outbox_event
				where published_at is null""");
		gauge(registry, "terrawatch.alerts.unconfirmed", "Open heat alerts that nobody has confirmed",
				"select count(*) from alert where state in ('OPEN', 'NOTIFIED', 'ESCALATED')")
			.register(registry);
	}

	private void seconds(MeterRegistry registry, String name, String description, String sql) {
		gauge(registry, name, description, sql).baseUnit("seconds").register(registry);
	}

	private Gauge.Builder<?> gauge(MeterRegistry registry, String name, String description, String sql) {
		return Gauge.builder(name, () -> this.jdbc.sql(sql).query(Double.class).single()).description(description);
	}

}

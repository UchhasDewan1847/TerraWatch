package com.terrawatch;

import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** For the few tests that must really commit. The others are rolled back. */
@Component
public class DatabaseCleaner {

	private final JdbcClient jdbc;

	private final StringRedisTemplate redis;

	DatabaseCleaner(JdbcClient jdbc, StringRedisTemplate redis) {
		this.jdbc = jdbc;
		this.redis = redis;
	}

	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public void clean() {
		this.jdbc.sql("""
				truncate earthquake, company, app_user, refresh_token, site, site_contact, risk_forecast, alert, alert_event,
				         outbox_event, audit_log, weather_reading, data_import, import_error,
				         incident, site_report, batch_job_instance, batch_job_execution, batch_job_execution_params,
				         batch_job_execution_context, batch_step_execution, batch_step_execution_context
				""").update();
		this.redis.execute((RedisCallback<Object>) (connection) -> {
			connection.serverCommands().flushDb();
			return null;
		});
	}

}

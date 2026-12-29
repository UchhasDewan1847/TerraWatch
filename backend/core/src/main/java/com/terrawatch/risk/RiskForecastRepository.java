package com.terrawatch.risk;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.terrawatch.messages.HeatLevel;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

/** Uses plain SQL, because JPA has no simple way to insert or update in one statement. */
@Repository
class RiskForecastRepository {

	private final JdbcTemplate jdbc;

	RiskForecastRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	void saveAll(long siteId, List<HourlyRisk> hours, Instant now) {
		this.jdbc.batchUpdate("""
				insert into risk_forecast (site_id, forecast_hour, temperature_c, humidity, heat_index_c, level,
				                           rule_version, updated_at)
				values (?, ?, ?, ?, ?, ?, ?, ?)
				on conflict (site_id, forecast_hour) do update
				set temperature_c = excluded.temperature_c, humidity = excluded.humidity,
				    heat_index_c = excluded.heat_index_c, level = excluded.level,
				    rule_version = excluded.rule_version, updated_at = excluded.updated_at
				""",
				hours.stream()
					.map((hour) -> new Object[] { siteId, utc(hour.hour()), hour.temperatureC(), hour.humidity(),
							hour.heatIndexC(), hour.level().name(), HeatIndex.RULE_VERSION, utc(now) })
					.toList());
	}

	List<HourlyRisk> findBetween(long siteId, Instant from, Instant to) {
		return this.jdbc.query("""
				select forecast_hour, temperature_c, humidity, heat_index_c, level from risk_forecast
				where site_id = ? and forecast_hour >= ? and forecast_hour < ? order by forecast_hour
				""", RiskForecastRepository::toRisk, siteId, utc(from), utc(to));
	}

	Map<Long, List<HourlyRisk>> findBetween(List<Long> siteIds, Instant from, Instant to) {
		Map<Long, List<HourlyRisk>> hours = new LinkedHashMap<>();
		siteIds.forEach((id) -> hours.put(id, new ArrayList<>()));
		this.jdbc.query("""
				select site_id, forecast_hour, temperature_c, humidity, heat_index_c, level from risk_forecast
				where site_id = any (?) and forecast_hour >= ? and forecast_hour < ? order by forecast_hour
				""", (RowCallbackHandler) (row) -> hours.get(row.getLong("site_id")).add(toRisk(row, 0)),
				siteIds.toArray(Long[]::new), utc(from), utc(to));
		return hours;
	}

	private static HourlyRisk toRisk(ResultSet row, int number) throws SQLException {
		return new HourlyRisk(row.getObject("forecast_hour", OffsetDateTime.class).toInstant(),
				row.getDouble("temperature_c"), row.getDouble("humidity"), row.getDouble("heat_index_c"),
				HeatLevel.valueOf(row.getString("level")));
	}

	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

}

package com.terrawatch.history;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

import com.terrawatch.messages.HeatLevel;
import com.terrawatch.risk.HourlyRisk;
import com.terrawatch.sites.SiteInfo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Past weather, one row for each site and hour. */
@Service
public class WeatherHistory {

	private static final int ROWS_PER_BATCH = 1000;

	private final JdbcTemplate jdbcTemplate;

	private final JdbcClient jdbc;

	WeatherHistory(JdbcTemplate jdbcTemplate, JdbcClient jdbc) {
		this.jdbcTemplate = jdbcTemplate;
		this.jdbc = jdbc;
	}

	/** Saves the hours. Loading the same hours again replaces them, so repeats do no harm. */
	@Transactional
	public void save(long siteId, List<HourlyRisk> hours) {
		this.jdbcTemplate.batchUpdate("""
				insert into weather_reading (site_id, reading_time, temperature_c, humidity, heat_index_c, level)
				values (?, ?, ?, ?, ?, ?)
				on conflict (site_id, reading_time) do update
				set temperature_c = excluded.temperature_c, humidity = excluded.humidity,
				    heat_index_c = excluded.heat_index_c, level = excluded.level
				""", hours, ROWS_PER_BATCH, (statement, hour) -> {
			statement.setLong(1, siteId);
			statement.setObject(2, hour.hour().atOffset(ZoneOffset.UTC));
			statement.setDouble(3, hour.temperatureC());
			statement.setDouble(4, hour.humidity());
			statement.setDouble(5, hour.heatIndexC());
			statement.setString(6, hour.level().name());
		});
	}

	/** Adds up the heat per month, where a month starts at midnight at the site. */
	@Transactional(readOnly = true)
	public Map<YearMonth, MonthlyHeat> monthlyHeat(SiteInfo site, Instant from, Instant to) {
		Map<YearMonth, MonthlyHeat> months = new HashMap<>();
		this.jdbc.sql("""
				select cast(date_trunc('month', reading_time at time zone :zone) as date) as month,
				       count(*) as known, count(*) filter (where level in (:levels)) as hot, max(heat_index_c) as hottest
				from weather_reading where site_id = :site and reading_time >= :from and reading_time < :to
				group by 1
				""")
			.param("zone", site.timezone())
			.param("levels",
					Arrays.stream(HeatLevel.values())
						.filter((level) -> level.isAtLeast(site.alertLevel()))
						.map(Enum::name)
						.toList())
			.param("site", site.id())
			.param("from", from.atOffset(ZoneOffset.UTC))
			.param("to", to.atOffset(ZoneOffset.UTC))
			.query((row) -> {
				months.put(YearMonth.from(row.getObject("month", LocalDate.class)),
						new MonthlyHeat(row.getInt("known"), row.getInt("hot"), row.getDouble("hottest")));
			});
		return months;
	}

	/** The heat level at each of these moments. A moment without known weather is left out. */
	@Transactional(readOnly = true)
	public Map<Instant, HeatLevel> levelsAt(long siteId, Collection<Instant> moments) {
		if (moments.isEmpty()) {
			return Map.of();
		}
		Map<Instant, HeatLevel> byHour = new HashMap<>();
		this.jdbc.sql("select reading_time, level from weather_reading where site_id = :site and reading_time in (:hours)")
			.param("site", siteId)
			.param("hours", moments.stream().map(WeatherHistory::hourOf).distinct().toList())
			.query((row) -> {
				byHour.put(row.getObject("reading_time", OffsetDateTime.class).toInstant(),
						HeatLevel.valueOf(row.getString("level")));
			});
		Map<Instant, HeatLevel> result = new HashMap<>();
		for (Instant moment : moments) {
			HeatLevel level = byHour.get(hourOf(moment).toInstant());
			if (level != null) {
				result.put(moment, level);
			}
		}
		return result;
	}

	public Optional<Instant> lastKnownHour(long siteId) {
		return this.jdbc.sql("select max(reading_time) from weather_reading where site_id = ?")
			.param(siteId)
			.query(OffsetDateTime.class)
			.optional()
			.map(OffsetDateTime::toInstant);
	}

	/** Temperatures by hour, in order of time. Unknown hours are missing. */
	@Transactional(readOnly = true)
	public SortedMap<Instant, Double> temperatures(long siteId, Instant from, Instant to) {
		SortedMap<Instant, Double> result = new TreeMap<>();
		this.jdbc.sql("""
				select reading_time, temperature_c from weather_reading
				where site_id = ? and reading_time >= ? and reading_time < ?
				""")
			.params(siteId, from.atOffset(ZoneOffset.UTC), to.atOffset(ZoneOffset.UTC))
			.query((row) -> {
				result.put(row.getObject("reading_time", OffsetDateTime.class).toInstant(),
						row.getDouble("temperature_c"));
			});
		return result;
	}

	private static OffsetDateTime hourOf(Instant moment) {
		return moment.truncatedTo(ChronoUnit.HOURS).atOffset(ZoneOffset.UTC);
	}

}

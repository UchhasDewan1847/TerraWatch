package com.terrawatch.prediction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.terrawatch.ml.TemperaturePrediction;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class PredictionRepository {

	private final JdbcClient jdbc;

	private final JdbcTemplate jdbcTemplate;

	PredictionRepository(JdbcClient jdbc, JdbcTemplate jdbcTemplate) {
		this.jdbc = jdbc;
		this.jdbcTemplate = jdbcTemplate;
	}

	/** Forgets sites that no longer exist. */
	void deleteExcept(List<Long> siteIds) {
		this.jdbc.sql("delete from prediction_run where not (site_id = any (?))")
			.param(siteIds.toArray(Long[]::new))
			.update();
	}

	boolean exists(long siteId, Instant firstHour) {
		return this.jdbc.sql("select exists (select 1 from prediction_run where site_id = ? and first_hour = ?)")
			.params(siteId, utc(firstHour))
			.query(Boolean.class)
			.single();
	}

	@Transactional
	public void save(long siteId, Instant firstHour, TemperaturePrediction prediction, Instant now) {
		TemperaturePrediction.Score score = prediction.score();
		this.jdbc.sql("""
				insert into prediction_run (site_id, first_hour, created_at, test_days, model_error, yesterday_error,
				                            usual_error, inside_range)
				values (?, ?, ?, ?, ?, ?, ?, ?)
				""")
			.params(siteId, utc(firstHour), utc(now), score.days(), score.model(), score.yesterday(), score.usual(),
					score.insideRange())
			.update();
		this.jdbcTemplate.batchUpdate("""
				insert into prediction_hour (site_id, first_hour, hour, temperature_c, low_c, high_c, yesterday_c)
				values (?, ?, ?, ?, ?, ?, ?)
				""",
				prediction.hours()
					.stream()
					.map((hour) -> new Object[] { siteId, utc(firstHour), utc(hour.time()), hour.temperature(),
							hour.low(), hour.high(), hour.yesterday() })
					.toList());
	}

	void saveProblem(long siteId, Instant firstHour, String problem, Instant now) {
		this.jdbc.sql("insert into prediction_run (site_id, first_hour, created_at, problem) values (?, ?, ?, ?)")
			.params(siteId, utc(firstHour), utc(now), problem.substring(0, Math.min(300, problem.length())))
			.update();
	}

	Optional<Run> findLatest(long siteId) {
		return this.jdbc.sql("select * from prediction_run where site_id = ? order by first_hour desc limit 1")
			.param(siteId)
			.query((row, number) -> new Run(row.getString("problem"), toScore(row),
					findRunHours(siteId, row.getObject("first_hour", OffsetDateTime.class))))
			.optional();
	}

	private List<TemperaturePrediction.Hour> findRunHours(long siteId, OffsetDateTime firstHour) {
		return this.jdbc.sql("select * from prediction_hour where site_id = ? and first_hour = ? order by hour")
			.params(siteId, firstHour)
			.query(PredictionRepository::toHour)
			.list();
	}

	/** All predicted hours since then, from every run. */
	List<TemperaturePrediction.Hour> findHours(long siteId, Instant from) {
		return this.jdbc.sql("select * from prediction_hour where site_id = ? and first_hour >= ?")
			.params(siteId, utc(from))
			.query(PredictionRepository::toHour)
			.list();
	}

	private static TemperaturePrediction.Hour toHour(ResultSet row, int number) throws SQLException {
		return new TemperaturePrediction.Hour(row.getObject("hour", OffsetDateTime.class).toInstant(),
				row.getDouble("temperature_c"), row.getDouble("low_c"), row.getDouble("high_c"),
				row.getDouble("yesterday_c"));
	}

	private static TemperaturePrediction.Score toScore(ResultSet row) throws SQLException {
		return (row.getObject("test_days") == null) ? null
				: new TemperaturePrediction.Score(row.getInt("test_days"), row.getDouble("model_error"),
						row.getDouble("yesterday_error"), row.getDouble("usual_error"),
						row.getDouble("inside_range"));
	}

	private static OffsetDateTime utc(Instant time) {
		return time.atOffset(ZoneOffset.UTC);
	}

	/**
	 * @param score nothing if there was a problem
	 */
	record Run(String problem, TemperaturePrediction.Score score, List<TemperaturePrediction.Hour> hours) {
	}

}

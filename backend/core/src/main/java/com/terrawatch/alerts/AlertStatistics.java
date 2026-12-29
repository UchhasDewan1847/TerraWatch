package com.terrawatch.alerts;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import com.terrawatch.sites.SiteInfo;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules may ask about past alerts. */
@Service
public class AlertStatistics {

	private final JdbcClient jdbc;

	AlertStatistics(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Counts alerts by the month in which the heat started, in the site's time zone. */
	@Transactional(readOnly = true)
	public Map<YearMonth, MonthlyAlerts> monthlyAlerts(SiteInfo site, Instant from, Instant to) {
		Map<YearMonth, MonthlyAlerts> months = new HashMap<>();
		this.jdbc.sql("""
				select cast(date_trunc('month', starts_at at time zone :zone) as date) as month, count(*) as total,
				       count(*) filter (where acknowledged_at is not null) as confirmed,
				       count(*) filter (where close_reason = 'UNCONFIRMED') as unconfirmed,
				       cast(extract(epoch from avg(acknowledged_at - opened_at)) / 60 as double precision) as minutes
				from alert where site_id = :site and starts_at >= :from and starts_at < :to
				group by 1
				""")
			.param("zone", site.timezone())
			.param("site", site.id())
			.param("from", from.atOffset(ZoneOffset.UTC))
			.param("to", to.atOffset(ZoneOffset.UTC))
			.query((row) -> {
				months.put(YearMonth.from(row.getObject("month", LocalDate.class)),
						new MonthlyAlerts(row.getInt("total"), row.getInt("confirmed"), row.getInt("unconfirmed"),
								row.getObject("minutes", Double.class)));
			});
		return months;
	}

}

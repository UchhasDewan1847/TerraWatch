package com.terrawatch.reports;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import com.terrawatch.sites.SiteInfo;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ReportRepository {

	private final JdbcClient jdbc;

	private final Clock clock;

	ReportRepository(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** Replaces an older calculation, so running the job twice changes nothing. */
	void save(SiteInfo site, SiteReport report) {
		this.jdbc.sql("""
				insert into site_report (site_id, month, company_id, site_name, known_hours, hot_hours, hottest_c, alerts,
				                         confirmed, unconfirmed, avg_minutes_to_confirm, incidents, incidents_in_heat,
				                         lost_days, calculated_at)
				values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				on conflict (site_id, month) do update
				set site_name = excluded.site_name, known_hours = excluded.known_hours, hot_hours = excluded.hot_hours,
				    hottest_c = excluded.hottest_c, alerts = excluded.alerts, confirmed = excluded.confirmed,
				    unconfirmed = excluded.unconfirmed, avg_minutes_to_confirm = excluded.avg_minutes_to_confirm,
				    incidents = excluded.incidents, incidents_in_heat = excluded.incidents_in_heat,
				    lost_days = excluded.lost_days, calculated_at = excluded.calculated_at
				""")
			.params(site.id(), report.month(), site.companyId(), report.siteName(), report.knownHours(),
					report.hotHours(), report.hottestC(), report.alerts(), report.confirmed(), report.unconfirmed(),
					report.avgMinutesToConfirm(), report.incidents(), report.incidentsInHeat(), report.lostDays(),
					this.clock.instant().atOffset(ZoneOffset.UTC))
			.update();
	}

	List<LocalDate> findMonths(long companyId) {
		return this.jdbc.sql("select distinct month from site_report where company_id = ? order by month desc")
			.param(companyId)
			.query(LocalDate.class)
			.list();
	}

	List<SiteReport> find(long companyId, LocalDate month) {
		return this.jdbc.sql("""
				select site_id, site_name, month, known_hours, hot_hours, hottest_c, alerts, confirmed, unconfirmed,
				       avg_minutes_to_confirm, incidents, incidents_in_heat, lost_days
				from site_report where company_id = ? and month = ? order by site_name
				""").params(companyId, month).query(SiteReport.class).list();
	}

	/** The oldest calculation, so the page never claims to be more up to date than it is. */
	OffsetDateTime findCalculatedAt(long companyId, LocalDate month) {
		return this.jdbc.sql("select min(calculated_at) from site_report where company_id = ? and month = ?")
			.params(companyId, month)
			.query(OffsetDateTime.class)
			.optional()
			.orElse(null);
	}

}

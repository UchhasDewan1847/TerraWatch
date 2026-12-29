package com.terrawatch.reports;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.terrawatch.alerts.AlertStatistics;
import com.terrawatch.alerts.MonthlyAlerts;
import com.terrawatch.history.MonthlyHeat;
import com.terrawatch.history.WeatherHistory;
import com.terrawatch.incidents.IncidentInfo;
import com.terrawatch.incidents.IncidentRegister;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.sites.SiteInfo;

import org.springframework.stereotype.Component;

/** Brings together what other modules know about a site. */
@Component
class ReportCalculator {

	private static final MonthlyHeat NO_WEATHER = new MonthlyHeat(0, 0, 0);

	private static final MonthlyAlerts NO_ALERTS = new MonthlyAlerts(0, 0, 0, null);

	private final WeatherHistory weather;

	private final AlertStatistics alerts;

	private final IncidentRegister incidents;

	ReportCalculator(WeatherHistory weather, AlertStatistics alerts, IncidentRegister incidents) {
		this.weather = weather;
		this.alerts = alerts;
		this.incidents = incidents;
	}

	/** Calculates every month, leaving out months about which nothing is known. */
	List<SiteReport> calculate(SiteInfo site, YearMonth first, YearMonth last) {
		ZoneId zone = ZoneId.of(site.timezone());
		Instant from = first.atDay(1).atStartOfDay(zone).toInstant();
		Instant to = last.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant();
		Map<YearMonth, MonthlyHeat> heat = this.weather.monthlyHeat(site, from, to);
		Map<YearMonth, MonthlyAlerts> alertCounts = this.alerts.monthlyAlerts(site, from, to);
		List<IncidentInfo> all = this.incidents.findForSite(site.id(), from, to);
		Map<Instant, HeatLevel> levels = this.weather.levelsAt(site.id(),
				all.stream().map(IncidentInfo::occurredAt).distinct().toList());
		Map<YearMonth, List<IncidentInfo>> incidentsByMonth = all.stream()
			.collect(Collectors.groupingBy((incident) -> YearMonth.from(incident.occurredAt().atZone(zone))));

		List<SiteReport> reports = new ArrayList<>();
		for (YearMonth month = first; !month.isAfter(last); month = month.plusMonths(1)) {
			if (heat.containsKey(month) || alertCounts.containsKey(month) || incidentsByMonth.containsKey(month)) {
				reports.add(combine(site, month, heat.getOrDefault(month, NO_WEATHER),
						alertCounts.getOrDefault(month, NO_ALERTS), incidentsByMonth.getOrDefault(month, List.of()),
						levels));
			}
		}
		return reports;
	}

	private static SiteReport combine(SiteInfo site, YearMonth month, MonthlyHeat heat, MonthlyAlerts alerts,
			List<IncidentInfo> incidents, Map<Instant, HeatLevel> levels) {
		long inHeat = incidents.stream()
			.map((incident) -> levels.get(incident.occurredAt()))
			.filter((level) -> level != null && level.isAtLeast(site.alertLevel()))
			.count();
		return new SiteReport(site.id(), site.name(), month.atDay(1), heat.knownHours(), heat.hotHours(),
				(heat.knownHours() > 0) ? heat.hottestC() : null, alerts.total(), alerts.confirmed(),
				alerts.unconfirmed(), alerts.averageMinutesToConfirm(), incidents.size(), (int) inHeat,
				incidents.stream().mapToInt(IncidentInfo::lostDays).sum());
	}

}

package com.terrawatch.internal;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;

import com.terrawatch.alerts.AlertDirectory;
import com.terrawatch.coreapi.AlertView;
import com.terrawatch.coreapi.SiteWeather;
import com.terrawatch.coreapi.TemperatureSeries;
import com.terrawatch.history.WeatherHistory;
import com.terrawatch.identity.UserDirectory;
import com.terrawatch.messages.SitePlace;
import com.terrawatch.security.CurrentUser;
import com.terrawatch.sites.SiteDirectory;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * What our other services may ask. The gateway does not know these addresses, so nobody
 * outside can call them. Everything below "system" also needs the internal key.
 */
@RestController
@RequestMapping("/internal")
class InternalController {

	private final AlertDirectory alerts;

	private final UserDirectory users;

	private final SiteDirectory sites;

	private final WeatherHistory history;

	InternalController(AlertDirectory alerts, UserDirectory users, SiteDirectory sites, WeatherHistory history) {
		this.alerts = alerts;
		this.users = users;
		this.sites = sites;
		this.history = history;
	}

	/** The other service passes on the user's token, so the usual rules apply here. */
	@GetMapping("/alerts/{id}")
	AlertView alert(CurrentUser user, @PathVariable long id) {
		return this.alerts.findVisible(user, id)
			.map((alert) -> new AlertView(alert.facts(), alert.active(), nameOf(user)))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert " + id + " not found"));
	}

	private String nameOf(CurrentUser user) {
		return this.users.findInCompany(user.companyId(), List.of(user.id())).getFirst().fullName();
	}

	@GetMapping("/system/sites")
	List<SitePlace> sites() {
		return this.sites.findAll()
			.stream()
			.map((site) -> new SitePlace(site.id(), site.latitude(), site.longitude()))
			.toList();
	}

	@GetMapping("/system/weather")
	List<SiteWeather> latestWeather() {
		return this.sites.findAll()
			.stream()
			.map((site) -> new SiteWeather(site.id(), this.history.lastKnownHour(site.id()).orElse(null)))
			.toList();
	}

	@GetMapping("/system/sites/{id}/temperatures")
	TemperatureSeries temperatures(@PathVariable long id, @RequestParam Instant from, @RequestParam Instant to) {
		SortedMap<Instant, Double> known = this.history.temperatures(id, from, to);
		if (known.isEmpty()) {
			return new TemperatureSeries(null, List.of());
		}
		List<Double> values = new ArrayList<>();
		for (Instant hour = known.firstKey(); !hour.isAfter(known.lastKey()); hour = hour.plus(1, ChronoUnit.HOURS)) {
			values.add(known.get(hour));
		}
		return new TemperatureSeries(known.firstKey(), values);
	}

}

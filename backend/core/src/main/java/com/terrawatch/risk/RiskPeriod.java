package com.terrawatch.risk;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.terrawatch.messages.HeatLevel;

/** A continuous stretch of hours at or above a site's alert level. */
public record RiskPeriod(Instant startsAt, Instant endsAt, HeatLevel peakLevel, double peakHeatIndexC) {

	/** A short dip does not end the danger, so it does not split a period in two. */
	private static final Duration LONGEST_DIP = Duration.ofHours(2);

	/** Finds the periods in hours that are sorted by time. */
	static List<RiskPeriod> find(List<HourlyRisk> hours, HeatLevel alertLevel) {
		List<RiskPeriod> periods = new ArrayList<>();
		for (HourlyRisk hour : hours) {
			if (!hour.level().isAtLeast(alertLevel)) {
				continue;
			}
			RiskPeriod next = new RiskPeriod(hour.hour(), hour.hour().plus(Duration.ofHours(1)), hour.level(),
					hour.heatIndexC());
			RiskPeriod last = periods.isEmpty() ? null : periods.getLast();
			if (last != null && !next.startsAt().isAfter(last.endsAt().plus(LONGEST_DIP))) {
				periods.set(periods.size() - 1, last.joinedWith(next));
			}
			else {
				periods.add(next);
			}
		}
		return List.copyOf(periods);
	}

	private RiskPeriod joinedWith(RiskPeriod later) {
		return new RiskPeriod(this.startsAt, later.endsAt,
				later.peakLevel.isAtLeast(this.peakLevel) ? later.peakLevel : this.peakLevel,
				Math.max(this.peakHeatIndexC, later.peakHeatIndexC));
	}

}

package com.terrawatch.risk;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import com.terrawatch.messages.HeatLevel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RiskPeriodTests {

	private static final Instant START = Instant.parse("2026-06-01T06:00:00Z");

	@Test
	void joinsHoursIntoOnePeriodWithItsPeak() {
		assertThat(find("low danger extreme danger low"))
			.containsExactly(new RiskPeriod(hour(1), hour(4), HeatLevel.EXTREME_DANGER, 55));
	}

	@Test
	void shortDipDoesNotSplitAPeriod() {
		assertThat(find("danger low low danger")).hasSize(1);
		assertThat(find("danger low low low danger")).hasSize(2);
	}

	@Test
	void ignoresHoursBelowTheAlertLevel() {
		assertThat(find("low caution low")).isEmpty();
		assertThat(find("")).isEmpty();
	}

	private static List<RiskPeriod> find(String levels) {
		String[] words = levels.isEmpty() ? new String[0] : levels.split(" ");
		return RiskPeriod.find(IntStream.range(0, words.length).mapToObj((i) -> switch (words[i]) {
			case "extreme" -> new HourlyRisk(hour(i), 45, 50, 55, HeatLevel.EXTREME_DANGER);
			case "danger" -> new HourlyRisk(hour(i), 38, 50, 45, HeatLevel.DANGER);
			case "caution" -> new HourlyRisk(hour(i), 28, 50, 29, HeatLevel.CAUTION);
			default -> new HourlyRisk(hour(i), 20, 50, 20, HeatLevel.LOW);
		}).toList(), HeatLevel.DANGER);
	}

	private static Instant hour(int hours) {
		return START.plus(Duration.ofHours(hours));
	}

}

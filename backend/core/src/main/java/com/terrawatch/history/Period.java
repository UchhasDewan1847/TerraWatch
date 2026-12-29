package com.terrawatch.history;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A stretch of days. Both days are included. */
record Period(LocalDate from, LocalDate to) {

	/** Splits a long period into calendar years, so each request stays a reasonable size. */
	List<Period> byYear() {
		List<Period> years = new ArrayList<>();
		for (LocalDate start = this.from; !start.isAfter(this.to); start = start.plusYears(1).withDayOfYear(1)) {
			LocalDate end = start.withDayOfYear(start.lengthOfYear());
			years.add(new Period(start, end.isBefore(this.to) ? end : this.to));
		}
		return years;
	}

}

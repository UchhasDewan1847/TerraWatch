package com.terrawatch.messages;

import java.time.Instant;

/** What an alert warns about, as other services see it. */
public record AlertFacts(long id, long companyId, HeatLevel level, long feelsLikeC, Instant startsAt, Instant endsAt,
		String timezone) {
}

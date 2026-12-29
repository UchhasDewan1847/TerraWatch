package com.terrawatch.alerts;

import java.time.Instant;
import java.util.List;

import com.terrawatch.messages.HeatLevel;

record AlertResponse(long id, long siteId, String siteName, String timezone, AlertState state, HeatLevel level,
		double peakHeatIndexC, Instant startsAt, Instant endsAt, String acknowledgedByName, Instant acknowledgedAt,
		CloseReason closeReason) {

	static AlertResponse from(Alert alert) {
		return new AlertResponse(alert.getId(), alert.getSiteId(), alert.getSiteName(), alert.getTimezone(),
				alert.getState(), alert.getLevel(), alert.getPeakHeatIndexC(), alert.getStartsAt(), alert.getEndsAt(),
				alert.getAcknowledgedByName(), alert.getAcknowledgedAt(), alert.getCloseReason());
	}

	record Event(AlertEvent.Type type, String userName, Instant createdAt) {

		static List<Event> from(Alert alert) {
			return alert.getEvents()
				.stream()
				.map((event) -> new Event(event.getType(), event.getUserName(), event.getCreatedAt()))
				.toList();
		}

	}

}

package com.terrawatch.messages;

import java.time.Instant;

/**
 * The message sent when a person must be told about an alert. It holds everything the
 * receiver needs, so the receiver never has to ask this module.
 */
public record AlertNotification(long alertId, String recipientName, String recipientEmail, boolean escalated,
		String siteName, String timezone, HeatLevel level, double peakHeatIndexC, Instant startsAt, Instant endsAt) {
}

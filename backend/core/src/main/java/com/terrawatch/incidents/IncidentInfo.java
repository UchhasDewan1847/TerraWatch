package com.terrawatch.incidents;

import java.time.Instant;

public record IncidentInfo(Instant occurredAt, IncidentType type, int lostDays) {
}

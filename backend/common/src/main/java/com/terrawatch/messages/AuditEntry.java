package com.terrawatch.messages;

import java.time.Instant;

/**
 * @param userId who did it, or nothing if the application did it by itself
 * @param targetId what it was done to, or nothing
 */
public record AuditEntry(Long userId, String action, Long targetId, Instant at) {
}

package com.terrawatch.alerts;

/**
 * @param total also includes alerts that were cancelled or are still open
 * @param averageMinutesToConfirm empty when nobody confirmed
 */
public record MonthlyAlerts(int total, int confirmed, int unconfirmed, Double averageMinutesToConfirm) {
}

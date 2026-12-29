package com.terrawatch.history;

/**
 * @param knownHours hours for which we have weather, so gaps stay visible
 * @param hotHours hours at or above the site's alert level
 */
public record MonthlyHeat(int knownHours, int hotHours, double hottestC) {
}

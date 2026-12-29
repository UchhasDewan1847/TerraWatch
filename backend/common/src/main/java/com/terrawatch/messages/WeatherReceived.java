package com.terrawatch.messages;

import java.util.List;

public record WeatherReceived(long siteId, List<WeatherHour> hours) {
}

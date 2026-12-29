package com.terrawatch.messages;

import java.util.List;

public record WeatherWanted(List<SitePlace> sites) {
}

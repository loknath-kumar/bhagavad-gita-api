package com.loknathkumar.bhagavadgita.api.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param timeZone        zone used to decide "today" for the verse of the day
 * @param corsOrigins     browser origins allowed to call the API (the Next.js site)
 * @param importOnStartup load the bundled edition into an empty database at startup
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(String timeZone, List<String> corsOrigins, boolean importOnStartup) {

    public AppProperties {
        if (timeZone == null || timeZone.isBlank()) timeZone = "Asia/Kolkata";
        if (corsOrigins == null) corsOrigins = List.of();
    }
}

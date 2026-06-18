package com.stockwatcher.dto;

import java.time.Instant;

public record ChartEventDto(
        String id,
        String type,
        String tone,
        String label,
        String title,
        String description,
        String url,
        String themeName,
        String source,
        Double score,
        Instant time
) {
}

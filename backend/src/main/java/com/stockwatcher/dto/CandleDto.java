package com.stockwatcher.dto;

import java.time.Instant;

public record CandleDto(
        Instant time,
        Double open,
        Double high,
        Double low,
        Double close,
        Long volume
) {
}

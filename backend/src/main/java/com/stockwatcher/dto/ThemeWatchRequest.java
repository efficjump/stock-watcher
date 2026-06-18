package com.stockwatcher.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ThemeWatchRequest(
        @NotBlank @Size(max = 160) String name,
        @Size(max = 1000) String query,
        Boolean enabled,
        @Min(60) @Max(86400) Integer refreshIntervalSeconds,
        @Min(1) @Max(30) Integer maxRecommendations
) {
}

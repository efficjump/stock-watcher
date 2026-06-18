package com.stockwatcher.dto;

import jakarta.validation.constraints.NotNull;

public record SystemSettingRequest(
        @NotNull String value,
        String description
) {
}

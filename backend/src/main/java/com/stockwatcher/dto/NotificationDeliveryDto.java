package com.stockwatcher.dto;

import java.time.Instant;

public record NotificationDeliveryDto(
        Long id,
        String alertId,
        String channelName,
        String channelType,
        String severity,
        String status,
        String symbol,
        String title,
        String message,
        Instant createdAt
) {
}

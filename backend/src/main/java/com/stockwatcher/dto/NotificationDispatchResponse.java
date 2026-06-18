package com.stockwatcher.dto;

import java.util.List;

public record NotificationDispatchResponse(
        int considered,
        int delivered,
        int skipped,
        int failed,
        List<NotificationDeliveryDto> deliveries
) {
}

package com.stockwatcher.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.NotificationDeliveryLog;
import com.stockwatcher.dto.AlertSignalDto;
import com.stockwatcher.dto.NotificationDeliveryDto;
import com.stockwatcher.dto.NotificationDispatchResponse;
import com.stockwatcher.repository.NotificationDeliveryLogRepository;
import com.stockwatcher.security.CurrentUserService;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AlertNotificationService {
    private static final TypeReference<List<NotificationChannelConfig>> CHANNEL_LIST_TYPE = new TypeReference<>() {
    };

    private final InsightService insightService;
    private final SystemSettingService settings;
    private final NotificationDeliveryLogRepository deliveryLogRepository;
    private final RestClient restClient;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    public AlertNotificationService(
            InsightService insightService,
            SystemSettingService settings,
            NotificationDeliveryLogRepository deliveryLogRepository,
            RestClient restClient,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper
    ) {
        this.insightService = insightService;
        this.settings = settings;
        this.deliveryLogRepository = deliveryLogRepository;
        this.restClient = restClient;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
    }

    public NotificationDispatchResponse dispatchCurrentAlerts(boolean dryRun) {
        List<AlertSignalDto> alerts = insightService.alerts().stream()
                .filter(this::shouldNotify)
                .toList();
        List<NotificationChannelConfig> channels = channels();
        List<NotificationDeliveryDto> deliveries = new ArrayList<>();
        int skipped = 0;
        int delivered = 0;
        int failed = 0;

        if (!enabled()) {
            return new NotificationDispatchResponse(alerts.size(), 0, alerts.size(), 0, deliveries);
        }

        for (AlertSignalDto alert : alerts) {
            if (channels.isEmpty()) {
                skipped++;
                continue;
            }
            for (NotificationChannelConfig channel : channels) {
                if (recentlySent(alert, channel)) {
                    skipped++;
                    continue;
                }
                if (dryRun) {
                    deliveries.add(delivery(alert, channel, "DRY_RUN", "발송 리허설"));
                    skipped++;
                    continue;
                }
                try {
                    post(channel, alert);
                    NotificationDeliveryLog saved = save(alert, channel, "SENT", "발송 완료");
                    deliveries.add(delivery(saved));
                    delivered++;
                } catch (Exception exception) {
                    NotificationDeliveryLog saved = save(alert, channel, "FAILED", shorten(exception.getMessage(), 1000));
                    deliveries.add(delivery(saved));
                    failed++;
                }
            }
        }
        return new NotificationDispatchResponse(alerts.size(), delivered, skipped, failed, deliveries);
    }

    public List<NotificationDeliveryDto> history() {
        return deliveryLogRepository.findTop50ByOwnerOrderByCreatedAtDesc(currentUserService.requireUser()).stream()
                .map(this::delivery)
                .toList();
    }

    private boolean enabled() {
        return !"false".equalsIgnoreCase(settings.value("notification.enabled", "true"));
    }

    private boolean shouldNotify(AlertSignalDto alert) {
        int minRank = severityRank(settings.value("notification.minSeverity", "warning"));
        return severityRank(alert.severity()) >= minRank;
    }

    private List<NotificationChannelConfig> channels() {
        String json = settings.value("notification.channelsJson", "[]");
        try {
            List<NotificationChannelConfig> parsed = objectMapper.readValue(json, CHANNEL_LIST_TYPE);
            return parsed.stream()
                    .filter(channel -> channel.enabled() == null || channel.enabled())
                    .filter(channel -> channel.url() != null && !channel.url().isBlank())
                    .map(channel -> new NotificationChannelConfig(
                            firstNonBlank(channel.name(), "channel"),
                            firstNonBlank(channel.type(), "generic").toLowerCase(Locale.ROOT),
                            channel.url().trim(),
                            true
                    ))
                    .toList();
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private boolean recentlySent(AlertSignalDto alert, NotificationChannelConfig channel) {
        int minutes = intSetting("notification.dedupeMinutes", 30, 0, 1440);
        if (minutes <= 0) {
            return false;
        }
        return deliveryLogRepository.existsByOwnerAndAlertKeyAndChannelNameAndCreatedAtAfter(
                currentUserService.requireUser(),
                AlertKeyNormalizer.normalize(alert.id()),
                channel.name(),
                Instant.now().minus(minutes, ChronoUnit.MINUTES)
        );
    }

    private void post(NotificationChannelConfig channel, AlertSignalDto alert) {
        restClient.post()
                .uri(channel.url())
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload(channel, alert))
                .retrieve()
                .toBodilessEntity();
    }

    private Map<String, Object> payload(NotificationChannelConfig channel, AlertSignalDto alert) {
        String text = "[%s] %s%s - %s".formatted(
                alert.severity().toUpperCase(Locale.ROOT),
                alert.symbol() == null ? "" : alert.symbol() + " ",
                alert.title(),
                alert.message()
        );
        if ("discord".equals(channel.type())) {
            return Map.of("content", text);
        }
        if ("slack".equals(channel.type())) {
            return Map.of("text", text);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("severity", alert.severity());
        payload.put("title", alert.title());
        payload.put("message", alert.message());
        payload.put("symbol", alert.symbol());
        payload.put("themeName", alert.themeName());
        payload.put("score", alert.score());
        payload.put("createdAt", alert.createdAt());
        payload.put("text", text);
        return payload;
    }

    private NotificationDeliveryLog save(
            AlertSignalDto alert,
            NotificationChannelConfig channel,
            String status,
            String message
    ) {
        NotificationDeliveryLog log = new NotificationDeliveryLog();
        log.setOwner(currentUserService.requireUser());
        log.setAlertKey(AlertKeyNormalizer.normalize(alert.id()));
        log.setChannelName(channel.name());
        log.setChannelType(channel.type());
        log.setSeverity(alert.severity());
        log.setStatus(status);
        log.setSymbol(alert.symbol());
        log.setTitle(alert.title());
        log.setMessage(message);
        return deliveryLogRepository.save(log);
    }

    private NotificationDeliveryDto delivery(NotificationDeliveryLog log) {
        return new NotificationDeliveryDto(
                log.getId(),
                log.getAlertKey(),
                log.getChannelName(),
                log.getChannelType(),
                log.getSeverity(),
                log.getStatus(),
                log.getSymbol(),
                log.getTitle(),
                log.getMessage(),
                log.getCreatedAt()
        );
    }

    private NotificationDeliveryDto delivery(AlertSignalDto alert, NotificationChannelConfig channel, String status, String message) {
        return new NotificationDeliveryDto(
                null,
                AlertKeyNormalizer.normalize(alert.id()),
                channel.name(),
                channel.type(),
                alert.severity(),
                status,
                alert.symbol(),
                alert.title(),
                message,
                Instant.now()
        );
    }

    private int severityRank(String severity) {
        return switch (severity == null ? "" : severity.toLowerCase(Locale.ROOT)) {
            case "danger" -> 3;
            case "warning" -> 2;
            case "positive" -> 1;
            default -> 0;
        };
    }

    private int intSetting(String key, int fallback, int min, int max) {
        try {
            int parsed = Integer.parseInt(settings.value(key, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, parsed));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private String firstNonBlank(String first, String fallback) {
        return first == null || first.isBlank() ? fallback : first.trim();
    }

    private String shorten(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private record NotificationChannelConfig(String name, String type, String url, Boolean enabled) {
    }
}

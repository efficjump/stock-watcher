package com.stockwatcher.service;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.domain.AlertActionItem;
import com.stockwatcher.dto.AlertActionItemDto;
import com.stockwatcher.dto.AlertActionItemRequest;
import com.stockwatcher.dto.AlertSignalDto;
import com.stockwatcher.repository.AlertActionItemRepository;
import com.stockwatcher.security.CurrentUserService;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class AlertActionItemService {
    private static final List<String> ACTIVE_STATUSES = List.of("OPEN", "ACKNOWLEDGED");

    private final AlertActionItemRepository repository;
    private final CurrentUserService currentUserService;

    public AlertActionItemService(AlertActionItemRepository repository, CurrentUserService currentUserService) {
        this.repository = repository;
        this.currentUserService = currentUserService;
    }

    @Transactional
    public List<AlertActionItemDto> syncWithAlerts(List<AlertSignalDto> alerts) {
        AppUser owner = currentUserService.requireUser();
        for (AlertSignalDto alert : alerts) {
            if (alert.id() == null || alert.id().isBlank()) {
                continue;
            }
            String alertKey = AlertKeyNormalizer.normalize(alert.id());
            AlertActionItem item = repository.findByOwnerAndAlertKey(owner, alertKey)
                    .orElseGet(() -> {
                        AlertActionItem created = new AlertActionItem();
                        created.setOwner(owner);
                        created.setAlertKey(alertKey);
                        return created;
                    });
            if (!ACTIVE_STATUSES.contains(normalizeStatus(item.getStatus()))) {
                continue;
            }
            item.setSeverity(defaultText(alert.severity(), "neutral"));
            item.setSymbol(blankToNull(alert.symbol()));
            item.setThemeName(blankToNull(alert.themeName()));
            item.setTitle(defaultText(alert.title(), "알림 확인"));
            item.setMessage(blankToNull(alert.message()));
            item.setScore(alert.score());
            item.setAlertCreatedAt(alert.createdAt());
            repository.save(item);
        }
        return active();
    }

    @Transactional
    public List<AlertActionItemDto> active() {
        return repository.findTop80ByOwnerAndStatusInOrderByUpdatedAtDesc(currentUserService.requireUser(), ACTIVE_STATUSES).stream()
                .sorted(Comparator
                        .comparing((AlertActionItem item) -> severityRank(item.getSeverity()), Comparator.reverseOrder())
                        .thenComparing(AlertActionItem::getAlertCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(AlertActionItem::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::dto)
                .toList();
    }

    @Transactional
    public AlertActionItemDto update(Long id, AlertActionItemRequest request) {
        AppUser owner = currentUserService.requireUser();
        AlertActionItem item = repository.findByIdAndOwner(id, owner)
                .orElseThrow(() -> new IllegalArgumentException("액션 항목을 찾을 수 없습니다."));
        String status = normalizeStatus(request == null ? null : request.status());
        item.setStatus(status);
        item.setActionNote(blankToNull(request == null ? null : request.actionNote()));
        item.setLinkedMemoId(request == null ? null : request.linkedMemoId());
        item.setCompletedAt(ACTIVE_STATUSES.contains(status) ? null : Instant.now());
        return dto(repository.save(item));
    }

    private AlertActionItemDto dto(AlertActionItem item) {
        return new AlertActionItemDto(
                item.getId(),
                item.getAlertKey(),
                item.getSeverity(),
                item.getSymbol(),
                item.getThemeName(),
                item.getTitle(),
                item.getMessage(),
                item.getScore(),
                item.getStatus(),
                item.getActionNote(),
                item.getLinkedMemoId(),
                item.getAlertCreatedAt(),
                item.getCompletedAt(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }

    private String normalizeStatus(String value) {
        if (value == null || value.isBlank()) {
            return "OPEN";
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "OPEN", "ACKNOWLEDGED", "DONE", "IGNORED" -> value.trim().toUpperCase(Locale.ROOT);
            default -> "OPEN";
        };
    }

    private int severityRank(String severity) {
        return switch (severity == null ? "" : severity.toLowerCase(Locale.ROOT)) {
            case "danger" -> 3;
            case "warning" -> 2;
            case "positive" -> 1;
            default -> 0;
        };
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

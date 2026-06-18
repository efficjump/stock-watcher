package com.stockwatcher.service;

import com.stockwatcher.domain.ThemeWatch;
import com.stockwatcher.repository.ThemeWatchRepository;
import com.stockwatcher.security.CurrentUserService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Component
public class ThemeResearchScheduler {
    private final ThemeWatchRepository themeWatchRepository;
    private final ThemeResearchService themeResearchService;
    private final SystemSettingService settings;
    private final CurrentUserService currentUserService;
    private final Map<Long, Instant> nextRuns = new HashMap<>();

    public ThemeResearchScheduler(
            ThemeWatchRepository themeWatchRepository,
            ThemeResearchService themeResearchService,
            SystemSettingService settings,
            CurrentUserService currentUserService
    ) {
        this.themeWatchRepository = themeWatchRepository;
        this.themeResearchService = themeResearchService;
        this.settings = settings;
        this.currentUserService = currentUserService;
    }

    @Scheduled(fixedDelay = 10000)
    public void tick() {
        Instant now = Instant.now();
        for (ThemeWatch theme : themeWatchRepository.findByEnabledTrueOrderByNameAsc()) {
            Instant nextRun = nextRuns.getOrDefault(theme.getId(), Instant.EPOCH);
            if (now.isBefore(nextRun)) {
                continue;
            }
            if (theme.getOwner() == null) {
                continue;
            }
            try {
                currentUserService.callAs(theme.getOwner(), () -> {
                    if ("false".equalsIgnoreCase(settings.value("research.enabled", "true"))) {
                        return null;
                    }
                    return themeResearchService.analyze(theme.getId(), true);
                });
            } catch (Exception ignored) {
                // Manual runs surface failures; the scheduler keeps other themes moving.
            } finally {
                nextRuns.put(theme.getId(), now.plusSeconds(Math.max(60, theme.getRefreshIntervalSeconds())));
            }
        }
    }
}

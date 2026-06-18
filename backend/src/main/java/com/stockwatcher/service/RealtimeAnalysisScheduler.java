package com.stockwatcher.service;

import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.repository.StockTargetRepository;
import com.stockwatcher.security.CurrentUserService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Component
public class RealtimeAnalysisScheduler {
    private final StockTargetRepository stockTargetRepository;
    private final AnalysisService analysisService;
    private final SystemSettingService settings;
    private final CurrentUserService currentUserService;
    private final Map<Long, Instant> nextRuns = new HashMap<>();

    public RealtimeAnalysisScheduler(
            StockTargetRepository stockTargetRepository,
            AnalysisService analysisService,
            SystemSettingService settings,
            CurrentUserService currentUserService
    ) {
        this.stockTargetRepository = stockTargetRepository;
        this.analysisService = analysisService;
        this.settings = settings;
        this.currentUserService = currentUserService;
    }

    @Scheduled(fixedDelay = 5000)
    public void tick() {
        Instant now = Instant.now();
        for (StockTarget target : stockTargetRepository.findByActiveTrueOrderBySymbolAsc()) {
            Instant nextRun = nextRuns.getOrDefault(target.getId(), Instant.EPOCH);
            if (now.isBefore(nextRun)) {
                continue;
            }
            if (target.getOwner() == null) {
                continue;
            }
            try {
                currentUserService.callAs(
                        target.getOwner(),
                        () -> analysisService.analyze(target.getId(), false, realtimeRange(), realtimeInterval())
                );
            } catch (Exception ignored) {
                // Failures are visible through manual analysis; the scheduler keeps other targets moving.
            } finally {
                nextRuns.put(target.getId(), now.plusSeconds(Math.max(10, target.getRefreshIntervalSeconds())));
            }
        }
    }

    private String realtimeRange() {
        return settings.value("analysis.realtimeRange", "5d");
    }

    private String realtimeInterval() {
        return settings.value("analysis.realtimeInterval", "1m");
    }
}

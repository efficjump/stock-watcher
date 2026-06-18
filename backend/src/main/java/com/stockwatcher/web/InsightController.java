package com.stockwatcher.web;

import com.stockwatcher.dto.AlertSignalDto;
import com.stockwatcher.dto.AlertActionItemDto;
import com.stockwatcher.dto.AlertActionItemRequest;
import com.stockwatcher.dto.CandidateInsightDto;
import com.stockwatcher.dto.ChartEventDto;
import com.stockwatcher.dto.MarketDataProviderStatusDto;
import com.stockwatcher.dto.MarketEventRequest;
import com.stockwatcher.dto.MarketEventResponse;
import com.stockwatcher.dto.NotificationDeliveryDto;
import com.stockwatcher.dto.NotificationDispatchRequest;
import com.stockwatcher.dto.NotificationDispatchResponse;
import com.stockwatcher.dto.PortfolioDashboardDto;
import com.stockwatcher.dto.RebalanceProposalDto;
import com.stockwatcher.dto.SignalTimelineItemDto;
import com.stockwatcher.dto.ThemePerformanceDto;
import com.stockwatcher.service.AlertNotificationService;
import com.stockwatcher.service.AlertActionItemService;
import com.stockwatcher.service.InsightService;
import com.stockwatcher.service.MarketDataService;
import com.stockwatcher.service.MarketEventService;
import com.stockwatcher.service.RebalanceService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/insights")
public class InsightController {
    private final InsightService insightService;
    private final AlertNotificationService alertNotificationService;
    private final AlertActionItemService alertActionItemService;
    private final MarketDataService marketDataService;
    private final MarketEventService marketEventService;
    private final RebalanceService rebalanceService;

    public InsightController(
            InsightService insightService,
            AlertNotificationService alertNotificationService,
            AlertActionItemService alertActionItemService,
            MarketDataService marketDataService,
            MarketEventService marketEventService,
            RebalanceService rebalanceService
    ) {
        this.insightService = insightService;
        this.alertNotificationService = alertNotificationService;
        this.alertActionItemService = alertActionItemService;
        this.marketDataService = marketDataService;
        this.marketEventService = marketEventService;
        this.rebalanceService = rebalanceService;
    }

    @GetMapping("/portfolio")
    public PortfolioDashboardDto portfolio() {
        return insightService.portfolio();
    }

    @GetMapping("/alerts")
    public List<AlertSignalDto> alerts() {
        return insightService.alerts();
    }

    @GetMapping("/action-items")
    public List<AlertActionItemDto> actionItems() {
        return alertActionItemService.active();
    }

    @PostMapping("/action-items/{id}")
    public AlertActionItemDto updateActionItem(
            @PathVariable Long id,
            @RequestBody(required = false) AlertActionItemRequest request
    ) {
        return alertActionItemService.update(id, request);
    }

    @PostMapping("/notifications/dispatch")
    public NotificationDispatchResponse dispatchNotifications(@RequestBody(required = false) NotificationDispatchRequest request) {
        return alertNotificationService.dispatchCurrentAlerts(request != null && Boolean.TRUE.equals(request.dryRun()));
    }

    @GetMapping("/notifications/history")
    public List<NotificationDeliveryDto> notificationHistory() {
        return alertNotificationService.history();
    }

    @GetMapping("/candidates")
    public List<CandidateInsightDto> candidates() {
        return insightService.promotionCandidates();
    }

    @GetMapping("/themes/performance")
    public List<ThemePerformanceDto> themePerformance() {
        return insightService.themePerformance();
    }

    @GetMapping("/market-data/providers")
    public List<MarketDataProviderStatusDto> marketDataProviders() {
        return marketDataService.providerStatuses();
    }

    @GetMapping("/events")
    public List<MarketEventResponse> marketEvents() {
        return marketEventService.upcoming();
    }

    @PostMapping("/events")
    public MarketEventResponse createMarketEvent(@Valid @RequestBody MarketEventRequest request) {
        return marketEventService.create(request);
    }

    @DeleteMapping("/events/{eventId}")
    public void deleteMarketEvent(@PathVariable Long eventId) {
        marketEventService.delete(eventId);
    }

    @GetMapping("/rebalance")
    public RebalanceProposalDto rebalance() {
        return rebalanceService.proposal();
    }

    @GetMapping("/stocks/{id}/events")
    public List<ChartEventDto> stockEvents(@PathVariable Long id) {
        return insightService.stockEvents(id);
    }

    @GetMapping("/stocks/{id}/calendar")
    public List<MarketEventResponse> stockCalendar(@PathVariable Long id) {
        return marketEventService.upcoming(id);
    }

    @PostMapping("/stocks/{id}/calendar/refresh")
    public List<MarketEventResponse> refreshStockCalendar(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean includeAi
    ) {
        return marketEventService.refresh(id, includeAi);
    }

    @GetMapping("/stocks/{id}/signals")
    public List<SignalTimelineItemDto> stockSignals(@PathVariable Long id) {
        return insightService.stockSignalTimeline(id);
    }
}

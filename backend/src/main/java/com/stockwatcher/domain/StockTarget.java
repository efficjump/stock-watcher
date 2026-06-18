package com.stockwatcher.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "stock_targets",
        uniqueConstraints = @UniqueConstraint(name = "uk_stock_target_owner_symbol", columnNames = {"owner_id", "symbol"})
)
public class StockTarget {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private AppUser owner;

    @NotBlank
    @Column(nullable = false, length = 64)
    private String symbol;

    @Column(length = 160)
    private String name;

    @Column(length = 80)
    private String exchangeName;

    @Column(length = 16)
    private String currency;

    @Column(nullable = false)
    private boolean active = true;

    @Min(10)
    @Max(86400)
    @Column(nullable = false)
    private int refreshIntervalSeconds = 60;

    @Column(nullable = false, length = 32)
    private String chartRange = "5d";

    @Column(nullable = false, length = 32)
    private String chartInterval = "1m";

    @Column(length = 2000)
    private String note;

    private BigDecimal lastPrice;
    private Double lastChangePercent;
    private Integer lastRecommendationLevel;

    @Column(length = 32)
    private String lastRecommendationAction;

    private Instant lastAnalyzedAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
        symbol = normalizeSymbol(symbol);
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        symbol = normalizeSymbol(symbol);
    }

    private String normalizeSymbol(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }

    public Long getId() {
        return id;
    }

    public AppUser getOwner() {
        return owner;
    }

    public void setOwner(AppUser owner) {
        this.owner = owner;
    }

    public String getSymbol() {
        return symbol;
    }

    public void setSymbol(String symbol) {
        this.symbol = normalizeSymbol(symbol);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getExchangeName() {
        return exchangeName;
    }

    public void setExchangeName(String exchangeName) {
        this.exchangeName = exchangeName;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public int getRefreshIntervalSeconds() {
        return refreshIntervalSeconds;
    }

    public void setRefreshIntervalSeconds(int refreshIntervalSeconds) {
        this.refreshIntervalSeconds = refreshIntervalSeconds;
    }

    public String getChartRange() {
        return chartRange;
    }

    public void setChartRange(String chartRange) {
        this.chartRange = chartRange;
    }

    public String getChartInterval() {
        return chartInterval;
    }

    public void setChartInterval(String chartInterval) {
        this.chartInterval = chartInterval;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public BigDecimal getLastPrice() {
        return lastPrice;
    }

    public void setLastPrice(BigDecimal lastPrice) {
        this.lastPrice = lastPrice;
    }

    public Double getLastChangePercent() {
        return lastChangePercent;
    }

    public void setLastChangePercent(Double lastChangePercent) {
        this.lastChangePercent = lastChangePercent;
    }

    public Integer getLastRecommendationLevel() {
        return lastRecommendationLevel;
    }

    public void setLastRecommendationLevel(Integer lastRecommendationLevel) {
        this.lastRecommendationLevel = lastRecommendationLevel;
    }

    public String getLastRecommendationAction() {
        return lastRecommendationAction;
    }

    public void setLastRecommendationAction(String lastRecommendationAction) {
        this.lastRecommendationAction = lastRecommendationAction;
    }

    public Instant getLastAnalyzedAt() {
        return lastAnalyzedAt;
    }

    public void setLastAnalyzedAt(Instant lastAnalyzedAt) {
        this.lastAnalyzedAt = lastAnalyzedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

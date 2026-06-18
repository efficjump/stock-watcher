package com.stockwatcher.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "analysis_runs")
public class AnalysisRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_target_id", nullable = false)
    private StockTarget stockTarget;

    private BigDecimal price;
    private Double changePercent;
    private Double signalScore;
    private Double confidence;
    private Integer recommendationLevel;
    private String chartRange;
    private String chartInterval;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private RecommendationAction recommendationAction;

    @Column(length = 1000)
    private String summary;

    @Column(columnDefinition = "TEXT")
    private String indicatorResultsJson;

    @Column(columnDefinition = "TEXT")
    private String tradePlanJson;

    @Column(columnDefinition = "TEXT")
    private String aiInsight;

    private Instant createdAt;

    @PrePersist
    void prePersist() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public StockTarget getStockTarget() {
        return stockTarget;
    }

    public void setStockTarget(StockTarget stockTarget) {
        this.stockTarget = stockTarget;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Double getChangePercent() {
        return changePercent;
    }

    public void setChangePercent(Double changePercent) {
        this.changePercent = changePercent;
    }

    public Double getSignalScore() {
        return signalScore;
    }

    public void setSignalScore(Double signalScore) {
        this.signalScore = signalScore;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public Integer getRecommendationLevel() {
        return recommendationLevel;
    }

    public void setRecommendationLevel(Integer recommendationLevel) {
        this.recommendationLevel = recommendationLevel;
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

    public RecommendationAction getRecommendationAction() {
        return recommendationAction;
    }

    public void setRecommendationAction(RecommendationAction recommendationAction) {
        this.recommendationAction = recommendationAction;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getIndicatorResultsJson() {
        return indicatorResultsJson;
    }

    public void setIndicatorResultsJson(String indicatorResultsJson) {
        this.indicatorResultsJson = indicatorResultsJson;
    }

    public String getTradePlanJson() {
        return tradePlanJson;
    }

    public void setTradePlanJson(String tradePlanJson) {
        this.tradePlanJson = tradePlanJson;
    }

    public String getAiInsight() {
        return aiInsight;
    }

    public void setAiInsight(String aiInsight) {
        this.aiInsight = aiInsight;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

package com.stockwatcher.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "backtest_runs")
public class BacktestRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_target_id", nullable = false)
    private StockTarget stockTarget;

    private LocalDate trainStart;
    private LocalDate trainEnd;
    private LocalDate testStart;
    private LocalDate testEnd;
    private Double startingCapital;
    private Double finalCapital;
    private Double returnPercent;
    private String benchmarkSymbol;
    private Double benchmarkReturnPercent;
    private Double excessReturnPercent;
    private Double maxDrawdownPercent;
    private Double sharpeRatio;
    private Double tradeCostAmount;
    private Double walkForwardScore;
    private Double winRate;
    private Integer trades;

    @Column(length = 64)
    private String bestIndicatorCode;

    private Double bestIndicatorAccuracy;

    @Column(columnDefinition = "TEXT")
    private String indicatorMetricsJson;

    @Column(columnDefinition = "TEXT")
    private String walkForwardWindowsJson;

    @Column(columnDefinition = "TEXT")
    private String aiRecommendation;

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

    public LocalDate getTrainStart() {
        return trainStart;
    }

    public void setTrainStart(LocalDate trainStart) {
        this.trainStart = trainStart;
    }

    public LocalDate getTrainEnd() {
        return trainEnd;
    }

    public void setTrainEnd(LocalDate trainEnd) {
        this.trainEnd = trainEnd;
    }

    public LocalDate getTestStart() {
        return testStart;
    }

    public void setTestStart(LocalDate testStart) {
        this.testStart = testStart;
    }

    public LocalDate getTestEnd() {
        return testEnd;
    }

    public void setTestEnd(LocalDate testEnd) {
        this.testEnd = testEnd;
    }

    public Double getStartingCapital() {
        return startingCapital;
    }

    public void setStartingCapital(Double startingCapital) {
        this.startingCapital = startingCapital;
    }

    public Double getFinalCapital() {
        return finalCapital;
    }

    public void setFinalCapital(Double finalCapital) {
        this.finalCapital = finalCapital;
    }

    public Double getReturnPercent() {
        return returnPercent;
    }

    public void setReturnPercent(Double returnPercent) {
        this.returnPercent = returnPercent;
    }

    public String getBenchmarkSymbol() {
        return benchmarkSymbol;
    }

    public void setBenchmarkSymbol(String benchmarkSymbol) {
        this.benchmarkSymbol = benchmarkSymbol;
    }

    public Double getBenchmarkReturnPercent() {
        return benchmarkReturnPercent;
    }

    public void setBenchmarkReturnPercent(Double benchmarkReturnPercent) {
        this.benchmarkReturnPercent = benchmarkReturnPercent;
    }

    public Double getExcessReturnPercent() {
        return excessReturnPercent;
    }

    public void setExcessReturnPercent(Double excessReturnPercent) {
        this.excessReturnPercent = excessReturnPercent;
    }

    public Double getMaxDrawdownPercent() {
        return maxDrawdownPercent;
    }

    public void setMaxDrawdownPercent(Double maxDrawdownPercent) {
        this.maxDrawdownPercent = maxDrawdownPercent;
    }

    public Double getSharpeRatio() {
        return sharpeRatio;
    }

    public void setSharpeRatio(Double sharpeRatio) {
        this.sharpeRatio = sharpeRatio;
    }

    public Double getTradeCostAmount() {
        return tradeCostAmount;
    }

    public void setTradeCostAmount(Double tradeCostAmount) {
        this.tradeCostAmount = tradeCostAmount;
    }

    public Double getWalkForwardScore() {
        return walkForwardScore;
    }

    public void setWalkForwardScore(Double walkForwardScore) {
        this.walkForwardScore = walkForwardScore;
    }

    public Double getWinRate() {
        return winRate;
    }

    public void setWinRate(Double winRate) {
        this.winRate = winRate;
    }

    public Integer getTrades() {
        return trades;
    }

    public void setTrades(Integer trades) {
        this.trades = trades;
    }

    public String getBestIndicatorCode() {
        return bestIndicatorCode;
    }

    public void setBestIndicatorCode(String bestIndicatorCode) {
        this.bestIndicatorCode = bestIndicatorCode;
    }

    public Double getBestIndicatorAccuracy() {
        return bestIndicatorAccuracy;
    }

    public void setBestIndicatorAccuracy(Double bestIndicatorAccuracy) {
        this.bestIndicatorAccuracy = bestIndicatorAccuracy;
    }

    public String getIndicatorMetricsJson() {
        return indicatorMetricsJson;
    }

    public void setIndicatorMetricsJson(String indicatorMetricsJson) {
        this.indicatorMetricsJson = indicatorMetricsJson;
    }

    public String getWalkForwardWindowsJson() {
        return walkForwardWindowsJson;
    }

    public void setWalkForwardWindowsJson(String walkForwardWindowsJson) {
        this.walkForwardWindowsJson = walkForwardWindowsJson;
    }

    public String getAiRecommendation() {
        return aiRecommendation;
    }

    public void setAiRecommendation(String aiRecommendation) {
        this.aiRecommendation = aiRecommendation;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

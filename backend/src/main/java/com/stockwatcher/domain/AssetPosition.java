package com.stockwatcher.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "asset_positions",
        uniqueConstraints = @UniqueConstraint(name = "uk_asset_position_target", columnNames = "stock_target_id")
)
public class AssetPosition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_target_id", nullable = false)
    private StockTarget stockTarget;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal averagePrice = BigDecimal.ZERO;

    @Column(precision = 24, scale = 8)
    private BigDecimal stopLossPrice;

    @Column(precision = 24, scale = 8)
    private BigDecimal takeProfitPrice;

    @Column(precision = 24, scale = 8)
    private BigDecimal addBuyPrice;

    @Column(precision = 24, scale = 8)
    private BigDecimal maxAdditionalBuyAmount;

    private Double targetWeightPercent;
    private Double riskBudgetPercent;
    private Double trailingStopPercent;

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 2000)
    private String note;

    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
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

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getAveragePrice() {
        return averagePrice;
    }

    public void setAveragePrice(BigDecimal averagePrice) {
        this.averagePrice = averagePrice;
    }

    public BigDecimal getStopLossPrice() {
        return stopLossPrice;
    }

    public void setStopLossPrice(BigDecimal stopLossPrice) {
        this.stopLossPrice = stopLossPrice;
    }

    public BigDecimal getTakeProfitPrice() {
        return takeProfitPrice;
    }

    public void setTakeProfitPrice(BigDecimal takeProfitPrice) {
        this.takeProfitPrice = takeProfitPrice;
    }

    public BigDecimal getAddBuyPrice() {
        return addBuyPrice;
    }

    public void setAddBuyPrice(BigDecimal addBuyPrice) {
        this.addBuyPrice = addBuyPrice;
    }

    public BigDecimal getMaxAdditionalBuyAmount() {
        return maxAdditionalBuyAmount;
    }

    public void setMaxAdditionalBuyAmount(BigDecimal maxAdditionalBuyAmount) {
        this.maxAdditionalBuyAmount = maxAdditionalBuyAmount;
    }

    public Double getTargetWeightPercent() {
        return targetWeightPercent;
    }

    public void setTargetWeightPercent(Double targetWeightPercent) {
        this.targetWeightPercent = targetWeightPercent;
    }

    public Double getRiskBudgetPercent() {
        return riskBudgetPercent;
    }

    public void setRiskBudgetPercent(Double riskBudgetPercent) {
        this.riskBudgetPercent = riskBudgetPercent;
    }

    public Double getTrailingStopPercent() {
        return trailingStopPercent;
    }

    public void setTrailingStopPercent(Double trailingStopPercent) {
        this.trailingStopPercent = trailingStopPercent;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

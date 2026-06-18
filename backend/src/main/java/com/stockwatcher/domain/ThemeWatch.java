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

import java.time.Instant;

@Entity
@Table(
        name = "theme_watches",
        uniqueConstraints = @UniqueConstraint(name = "uk_theme_watch_owner_name", columnNames = {"owner_id", "name"})
)
public class ThemeWatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private AppUser owner;

    @NotBlank
    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 1000)
    private String query;

    @Column(nullable = false)
    private boolean enabled = true;

    @Min(60)
    @Max(86400)
    @Column(nullable = false)
    private int refreshIntervalSeconds = 900;

    @Min(1)
    @Max(30)
    @Column(nullable = false)
    private int maxRecommendations = 10;

    @Column(length = 1600)
    private String lastSummary;

    private Double lastSentimentScore;
    private Double lastOpportunityScore;
    private Integer lastRecommendationCount;
    private Instant lastCollectedAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
        name = normalizeText(name);
        query = normalizeQuery(query, name);
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        name = normalizeText(name);
        query = normalizeQuery(query, name);
    }

    private String normalizeText(String value) {
        return value == null ? null : value.trim();
    }

    private String normalizeQuery(String value, String fallback) {
        String normalized = normalizeText(value);
        return normalized == null || normalized.isBlank() ? fallback : normalized;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = normalizeText(name);
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = normalizeQuery(query, name);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getRefreshIntervalSeconds() {
        return refreshIntervalSeconds;
    }

    public void setRefreshIntervalSeconds(int refreshIntervalSeconds) {
        this.refreshIntervalSeconds = refreshIntervalSeconds;
    }

    public int getMaxRecommendations() {
        return maxRecommendations;
    }

    public void setMaxRecommendations(int maxRecommendations) {
        this.maxRecommendations = maxRecommendations;
    }

    public String getLastSummary() {
        return lastSummary;
    }

    public void setLastSummary(String lastSummary) {
        this.lastSummary = lastSummary;
    }

    public Double getLastSentimentScore() {
        return lastSentimentScore;
    }

    public void setLastSentimentScore(Double lastSentimentScore) {
        this.lastSentimentScore = lastSentimentScore;
    }

    public Double getLastOpportunityScore() {
        return lastOpportunityScore;
    }

    public void setLastOpportunityScore(Double lastOpportunityScore) {
        this.lastOpportunityScore = lastOpportunityScore;
    }

    public Integer getLastRecommendationCount() {
        return lastRecommendationCount;
    }

    public void setLastRecommendationCount(Integer lastRecommendationCount) {
        this.lastRecommendationCount = lastRecommendationCount;
    }

    public Instant getLastCollectedAt() {
        return lastCollectedAt;
    }

    public void setLastCollectedAt(Instant lastCollectedAt) {
        this.lastCollectedAt = lastCollectedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

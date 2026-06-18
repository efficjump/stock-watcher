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

@Entity
@Table(name = "theme_research_runs")
public class ThemeResearchRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "theme_watch_id", nullable = false)
    private ThemeWatch themeWatch;

    @Column(nullable = false, length = 160)
    private String themeName;

    @Column(nullable = false, length = 1000)
    private String query;

    @Column(length = 1600)
    private String summary;

    private Double sentimentScore;
    private Double opportunityScore;

    @Column(columnDefinition = "TEXT")
    private String keyDriversJson;

    @Column(columnDefinition = "TEXT")
    private String risksJson;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String articlesJson;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String recommendationsJson;

    private Instant createdAt;

    @PrePersist
    void prePersist() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public ThemeWatch getThemeWatch() {
        return themeWatch;
    }

    public void setThemeWatch(ThemeWatch themeWatch) {
        this.themeWatch = themeWatch;
    }

    public String getThemeName() {
        return themeName;
    }

    public void setThemeName(String themeName) {
        this.themeName = themeName;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public Double getSentimentScore() {
        return sentimentScore;
    }

    public void setSentimentScore(Double sentimentScore) {
        this.sentimentScore = sentimentScore;
    }

    public Double getOpportunityScore() {
        return opportunityScore;
    }

    public void setOpportunityScore(Double opportunityScore) {
        this.opportunityScore = opportunityScore;
    }

    public String getKeyDriversJson() {
        return keyDriversJson;
    }

    public void setKeyDriversJson(String keyDriversJson) {
        this.keyDriversJson = keyDriversJson;
    }

    public String getRisksJson() {
        return risksJson;
    }

    public void setRisksJson(String risksJson) {
        this.risksJson = risksJson;
    }

    public String getArticlesJson() {
        return articlesJson;
    }

    public void setArticlesJson(String articlesJson) {
        this.articlesJson = articlesJson;
    }

    public String getRecommendationsJson() {
        return recommendationsJson;
    }

    public void setRecommendationsJson(String recommendationsJson) {
        this.recommendationsJson = recommendationsJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

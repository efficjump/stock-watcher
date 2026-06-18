package com.stockwatcher.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

@Entity
@Table(name = "indicator_definitions", uniqueConstraints = @UniqueConstraint(name = "uk_indicator_code", columnNames = "code"))
public class IndicatorDefinition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, length = 64)
    private String code;

    @NotBlank
    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 80)
    private String category = "TECHNICAL";

    @Column(nullable = false, length = 4000)
    private String description;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String defaultParamsJson = "{}";

    @Column(nullable = false)
    private boolean enabled = true;

    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
        code = normalizeCode(code);
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        code = normalizeCode(code);
    }

    private String normalizeCode(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = normalizeCode(code);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDefaultParamsJson() {
        return defaultParamsJson;
    }

    public void setDefaultParamsJson(String defaultParamsJson) {
        this.defaultParamsJson = defaultParamsJson;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

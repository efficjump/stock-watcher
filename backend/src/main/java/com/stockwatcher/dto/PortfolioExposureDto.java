package com.stockwatcher.dto;

public record PortfolioExposureDto(
        String name,
        String type,
        Double value,
        Double percent,
        Integer count
) {
}

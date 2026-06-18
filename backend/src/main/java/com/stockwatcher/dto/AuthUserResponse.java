package com.stockwatcher.dto;

public record AuthUserResponse(
        Long id,
        String username,
        String displayName
) {
}

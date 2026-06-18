package com.stockwatcher.dto;

public record AlertActionItemRequest(
        String status,
        String actionNote,
        Long linkedMemoId
) {
}

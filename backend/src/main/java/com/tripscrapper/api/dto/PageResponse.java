package com.tripscrapper.api.dto;

import java.util.List;

/**
 * Paged response envelope (API-CONTRACT GET /api/deals). Field names and shape
 * match the contract exactly.
 *
 * @param content       page of items
 * @param page          zero-based page index
 * @param size          page size
 * @param totalElements total matching elements across all pages
 * @param totalPages    total number of pages
 * @param sort          the sort key that was applied (e.g. {@code discount_desc})
 * @param <T>           item type
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        String sort
) {

    public static <T> PageResponse<T> of(List<T> content,
                                         int page,
                                         int size,
                                         long totalElements,
                                         String sort) {
        int totalPages = size > 0 ? (int) Math.ceil((double) totalElements / size) : 0;
        return new PageResponse<>(content, page, size, totalElements, totalPages, sort);
    }
}

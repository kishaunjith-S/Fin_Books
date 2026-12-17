package com.finbooks.common.response;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/**
 * The JSON shape of every paginated list in the API.
 *
 * Spring's own Page object is not returned directly: its JSON layout is an
 * internal detail that can change between versions, and the frontend needs a
 * shape it can rely on.
 *
 * @param <T> the type of each item, e.g. CustomerResponse
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    /** Converts a page of entities into a page of DTOs using the given mapper. */
    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(
                page.getContent().stream().map(mapper).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}

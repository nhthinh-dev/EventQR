package com.eventqr.backend.service;

import com.eventqr.backend.dto.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.function.Function;

/** Tiện ích phân trang: kẹp tham số (không trả lỗi → không phá client) và đổi Page sang PageResponse. */
public final class Pages {
    public static final int MAX_SIZE = 100;

    private Pages() {
    }

    /** page ≥ 0, 1 ≤ size ≤ 100. */
    public static PageRequest of(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_SIZE), sort);
    }

    public static PageRequest of(int page, int size) {
        return of(page, size, Sort.unsorted());
    }

    public static <E, R> PageResponse<R> toResponse(Page<E> p, Function<E, R> mapper) {
        List<R> content = p.getContent().stream().map(mapper).toList();
        return PageResponse.<R>builder()
                .content(content)
                .page(p.getNumber())
                .size(p.getSize())
                .totalPages(p.getTotalPages())
                .last(p.isLast())
                .build();
    }
}

package com.gdsc.boilerplate.springboot.platform.http;

import com.gdsc.boilerplate.springboot.platform.http.error.InvalidSyntaxException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public final class PaginationSupport {

    private PaginationSupport() {}

    public static Pageable toPageable(int page, int pageSize, int maxPageSize) {
        if (pageSize > maxPageSize) {
            throw new InvalidSyntaxException("page_size", "OUT_OF_RANGE");
        }
        return PageRequest.of(page - 1, pageSize);
    }
}

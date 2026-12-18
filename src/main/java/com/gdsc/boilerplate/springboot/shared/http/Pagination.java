package com.gdsc.boilerplate.springboot.shared.http;

import com.gdsc.boilerplate.springboot.shared.http.error.InvalidSyntaxException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public final class Pagination {

    private Pagination() {
    }

    public static Pageable toPageable(int page, int pageSize, int maxPageSize) {
        if (pageSize > maxPageSize) {
            throw new InvalidSyntaxException("page_size", "OUT_OF_RANGE");
        }
        if ((page - 1L) * pageSize > Integer.MAX_VALUE) {
            throw new InvalidSyntaxException("page", "OUT_OF_RANGE");
        }
        return PageRequest.of(page - 1, pageSize);
    }
}

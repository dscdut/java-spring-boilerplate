package com.gdsc.boilerplate.springboot.shared.http;

import java.util.List;

public record PageDto<T>(Long total, List<T> items) {
    public PageDto {
        items = List.copyOf(items);
    }
}

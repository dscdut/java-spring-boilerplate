package com.gdsc.boilerplate.springboot.platform.http;

import java.util.List;

public record PageDto<T>(Long total, List<T> items) {}

package com.gdsc.boilerplate.springboot.configuration.dto;

import java.util.List;

public record PageDto<T>(Long total, List<T> items) {}

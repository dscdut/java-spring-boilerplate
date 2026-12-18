package com.gdsc.boilerplate.springboot.shared.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.InvalidSyntaxException;
import org.junit.jupiter.api.Test;

class PaginationTest {

    @Test
    void offsetMustFitJpaFirstResult() {
        int lastPage = Integer.MAX_VALUE / 2 + 1;
        assertThat(Pagination.toPageable(lastPage, 2, 100).getOffset())
            .isEqualTo(Integer.MAX_VALUE - 1L);
        assertThatExceptionOfType(InvalidSyntaxException.class)
            .isThrownBy(() -> Pagination.toPageable(lastPage + 1, 2, 100))
            .satisfies(
                error -> assertThat(error.getFields())
                    .containsExactly(new ApiErrorResponse.Field("page", "OUT_OF_RANGE"))
            );
    }
}

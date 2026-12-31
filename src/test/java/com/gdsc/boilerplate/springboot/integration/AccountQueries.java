package com.gdsc.boilerplate.springboot.integration;

import static java.util.Objects.requireNonNull;

import org.springframework.jdbc.core.JdbcTemplate;

final class AccountQueries {

    private AccountQueries() {
    }

    static long userId(JdbcTemplate database, String email) {
        return requireNonNull(
            database.queryForObject("select id from users where email = ?", Long.class, email)
        );
    }

    static long roleId(JdbcTemplate database, String name) {
        return requireNonNull(
            database.queryForObject("select id from role where name = ?", Long.class, name)
        );
    }
}

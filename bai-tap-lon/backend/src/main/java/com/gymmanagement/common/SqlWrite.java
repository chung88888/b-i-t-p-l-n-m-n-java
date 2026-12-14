package com.gymmanagement.common;

import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;

public final class SqlWrite {

    private SqlWrite() {}

    public static long insert(JdbcClient.StatementSpec statement) {
        var keys = new GeneratedKeyHolder();
        statement.update(keys, "id");
        return Objects.requireNonNull(keys.getKey(), "Database did not return an ID").longValue();
    }
}

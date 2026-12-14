package com.gymmanagement.commerce.retail;

import com.gymmanagement.common.PageResponse;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RetailStore {
    private final JdbcClient database;

    RetailStore(JdbcClient database) {
        this.database = database;
    }

    JdbcClient.StatementSpec sql(String query) {
        return database.sql(query);
    }

    boolean exists(String query, Map<String, ?> args) {
        return sql("SELECT EXISTS (" + query + ")").params(args).query(Boolean.class).single();
    }

    <T> PageResponse<T> page(String select, String from, String order, Map<String, ?> args, RowMapper<T> mapper,
                             int page, int pageSize) {
        int offset = PageResponse.offset(page, pageSize);
        long total = sql("SELECT COUNT(*) " + from).params(args).query(Long.class).single();
        List<T> rows = sql(select + " " + from + " ORDER BY " + order + " LIMIT :limit OFFSET :offset")
            .params(args).param("limit", pageSize).param("offset", offset).query(mapper).list();
        return PageResponse.of(rows, page, pageSize, total);
    }

    void audit(long actor, String action, String type, long id, String reason) {
        sql("""
            INSERT INTO audit_logs (actor_user_id,action,object_type,object_id,outcome,metadata)
            VALUES (:actor,:action,:type,:id,'SUCCESS',JSON_OBJECT('reason',:reason))
            """).param("actor", actor).param("action", action).param("type", type).param("id", id)
            .param("reason", RetailRules.nullable(reason), Types.VARCHAR).update();
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.LocalDate;
import org.springframework.data.relational.core.dialect.Dialect;
import org.springframework.data.relational.core.dialect.PostgresDialect;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
@ConditionalOnEEVersion
public class AppChatUsageRepository {

    private final JdbcClient jdbcClient;
    private final boolean onConflictSupported;

    @SuppressFBWarnings("EI")
    public AppChatUsageRepository(Dialect dialect, JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
        this.onConflictSupported = dialect instanceof PostgresDialect;
    }

    public int deleteAllByUsageDateBefore(LocalDate before) {
        return jdbcClient.sql("DELETE FROM app_chat_usage WHERE usage_date < :before")
            .param("before", before)
            .update();
    }

    public int increment(long userId, long appInstanceId, LocalDate usageDate) {
        if (onConflictSupported) {
            return statement(
                """
                    INSERT INTO app_chat_usage (user_id, app_instance_id, usage_date, message_count)
                         VALUES (:userId, :appInstanceId, :usageDate, 1)
                    ON CONFLICT (user_id, app_instance_id, usage_date) DO UPDATE
                       SET message_count = app_chat_usage.message_count + 1
                    RETURNING message_count
                    """, userId, appInstanceId, usageDate)
                    .query(Integer.class)
                    .single();
        }

        int updatedRows = statement(
            """
                UPDATE app_chat_usage SET message_count = message_count + 1
                 WHERE user_id = :userId AND app_instance_id = :appInstanceId AND usage_date = :usageDate
                """, userId, appInstanceId, usageDate)
                .update();

        if (updatedRows == 0) {
            statement(
                """
                    INSERT INTO app_chat_usage (user_id, app_instance_id, usage_date, message_count)
                         VALUES (:userId, :appInstanceId, :usageDate, 1)
                    """, userId, appInstanceId, usageDate)
                    .update();
        }

        return statement(
            """
                SELECT message_count FROM app_chat_usage
                 WHERE user_id = :userId AND app_instance_id = :appInstanceId AND usage_date = :usageDate
                """, userId, appInstanceId, usageDate)
                .query(Integer.class)
                .single();
    }

    public long sumByAppInstanceIdAndUsageDate(long appInstanceId, LocalDate usageDate) {
        return jdbcClient
            .sql(
                "SELECT COALESCE(SUM(message_count), 0) FROM app_chat_usage " +
                    "WHERE app_instance_id = :appInstanceId AND usage_date = :usageDate")
            .param("appInstanceId", appInstanceId)
            .param("usageDate", usageDate)
            .query(Long.class)
            .single();
    }

    private JdbcClient.StatementSpec statement(String sql, long userId, long appInstanceId, LocalDate usageDate) {
        return jdbcClient.sql(sql)
            .param("userId", userId)
            .param("appInstanceId", appInstanceId)
            .param("usageDate", usageDate);
    }
}

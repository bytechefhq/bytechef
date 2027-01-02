/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
public class AppPreviewMessageRepository {

    private final JdbcClient jdbcClient;
    private final boolean onConflictSupported;

    @SuppressFBWarnings("EI")
    public AppPreviewMessageRepository(Dialect dialect, JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
        this.onConflictSupported = dialect instanceof PostgresDialect;
    }

    public void delete(long appId, long userId, int type) {
        jdbcClient.sql(
            "DELETE FROM app_preview_message WHERE app_id = :appId AND user_id = :userId AND type = :type")
            .param("appId", appId)
            .param("userId", userId)
            .param("type", type)
            .update();
    }

    public int deleteAllByCreatedDateBefore(Instant createdBefore) {
        return jdbcClient.sql("DELETE FROM app_preview_message WHERE created_date < :createdBefore")
            .param("createdBefore", Timestamp.from(createdBefore))
            .update();
    }

    public Optional<String> findContent(
        long appId, long userId, int type, String sourceHash, Instant createdAfter) {

        return jdbcClient.sql(
            """
                SELECT content FROM app_preview_message
                 WHERE app_id = :appId AND user_id = :userId AND type = :type AND source_hash = :sourceHash
                   AND created_date > :createdAfter
                """)
            .param("appId", appId)
            .param("userId", userId)
            .param("type", type)
            .param("sourceHash", sourceHash)
            .param("createdAfter", Timestamp.from(createdAfter))
            .query(String.class)
            .optional();
    }

    public Optional<String> findLatestContent(
        long appId, long userId, List<Integer> types, String sourceHash, Instant createdAfter) {

        return jdbcClient.sql(
            """
                SELECT content FROM app_preview_message
                 WHERE app_id = :appId AND user_id = :userId AND type IN (:types) AND source_hash = :sourceHash
                   AND created_date > :createdAfter
                 ORDER BY created_date DESC, type
                 FETCH FIRST 1 ROW ONLY
                """)
            .param("appId", appId)
            .param("userId", userId)
            .param("types", types)
            .param("sourceHash", sourceHash)
            .param("createdAfter", Timestamp.from(createdAfter))
            .query(String.class)
            .optional();
    }

    public void save(
        long appId, long userId, int type, String sourceHash, String content, boolean keepErrors, boolean withErrors,
        Instant createdDate, Instant errorsCreatedAfter) {

        Message message = new Message(
            appId, userId, type, sourceHash, content, keepErrors, withErrors, createdDate, errorsCreatedAfter);

        if (onConflictSupported) {
            statement(
                """
                    INSERT INTO app_preview_message
                           (app_id, user_id, type, source_hash, content, has_errors, created_date)
                    VALUES (:appId, :userId, :type, :sourceHash, :content, :withErrors, :createdDate)
                    ON CONFLICT (app_id, user_id, type) DO UPDATE
                       SET source_hash = EXCLUDED.source_hash, content = EXCLUDED.content,
                           has_errors = EXCLUDED.has_errors, created_date = EXCLUDED.created_date
                     WHERE NOT (:keepErrors AND app_preview_message.has_errors
                                AND app_preview_message.source_hash = :sourceHash
                                AND app_preview_message.created_date > :errorsCreatedAfter)
                    """, message)
                    .update();

            return;
        }

        int updatedRows = statement(
            """
                UPDATE app_preview_message
                   SET source_hash = :sourceHash, content = :content, has_errors = :withErrors,
                       created_date = :createdDate
                 WHERE app_id = :appId AND user_id = :userId AND type = :type
                   AND NOT (:keepErrors AND has_errors AND source_hash = :sourceHash
                            AND created_date > :errorsCreatedAfter)
                """, message)
                .update();

        if (updatedRows == 0) {
            statement(
                """
                    INSERT INTO app_preview_message
                           (app_id, user_id, type, source_hash, content, has_errors, created_date)
                    SELECT :appId, :userId, :type, :sourceHash, :content, :withErrors, :createdDate
                     WHERE NOT EXISTS (
                           SELECT 1 FROM app_preview_message
                            WHERE app_id = :appId AND user_id = :userId AND type = :type)
                    """, message)
                    .update();
        }
    }

    private JdbcClient.StatementSpec statement(String sql, Message message) {
        return jdbcClient.sql(sql)
            .param("appId", message.appId())
            .param("userId", message.userId())
            .param("type", message.type())
            .param("sourceHash", message.sourceHash())
            .param("content", message.content())
            .param("keepErrors", message.keepErrors())
            .param("withErrors", message.withErrors())
            .param("createdDate", Timestamp.from(message.createdDate()))
            .param("errorsCreatedAfter", Timestamp.from(message.errorsCreatedAfter()));
    }

    private record Message(
        long appId, long userId, int type, String sourceHash, String content, boolean keepErrors, boolean withErrors,
        Instant createdDate, Instant errorsCreatedAfter) {
    }
}

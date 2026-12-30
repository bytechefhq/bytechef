/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.repository;

import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.domain.TenantDeletion.Status;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes {@code public.tenant_deletion}. The table name is always qualified, because the current tenant's
 * schema comes first in the search path.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@DependsOnDatabaseInitialization
@Repository
public class TenantDeletionRepository {

    private static final Logger log = LoggerFactory.getLogger(TenantDeletionRepository.class);

    private final DataSource dataSource;

    @SuppressFBWarnings("EI")
    public TenantDeletionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Optional<TenantDeletion> findByTenantId(String tenantId) {
        String sql = "SELECT tenant_id, status, requested_by, requested_date, purge_after, teardown_date " +
            "FROM public.tenant_deletion WHERE tenant_id = ?";

        try (Connection connection = getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setString(1, tenantId);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                return resultSet.next() ? Optional.of(toTenantDeletion(resultSet)) : Optional.empty();
            }
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    public Set<String> findInactiveTenantIds() {
        String sql = "SELECT tenant_id FROM public.tenant_deletion WHERE status IN (?, ?)";

        try (Connection connection = getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setInt(1, Status.PENDING_DELETION.ordinal());
            preparedStatement.setInt(2, Status.PURGED.ordinal());

            Set<String> tenantIds = new HashSet<>();

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                while (resultSet.next()) {
                    tenantIds.add(resultSet.getString(1));
                }
            }

            return tenantIds;
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    /**
     * Returns the pending deletions whose grace period is over at the given time, the oldest first.
     */
    public List<TenantDeletion> findDuePurges(Instant instant) {
        String sql = "SELECT tenant_id, status, requested_by, requested_date, purge_after, teardown_date " +
            "FROM public.tenant_deletion WHERE status = ? AND purge_after <= ? ORDER BY purge_after";

        try (Connection connection = getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setInt(1, Status.PENDING_DELETION.ordinal());
            preparedStatement.setObject(2, toLocalDateTime(instant));

            return toTenantDeletions(preparedStatement);
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    /**
     * Returns the pending deletions whose teardown is not complete, the oldest request first.
     */
    public List<TenantDeletion> findPendingTeardowns() {
        String sql = "SELECT tenant_id, status, requested_by, requested_date, purge_after, teardown_date " +
            "FROM public.tenant_deletion WHERE status = ? AND teardown_date IS NULL ORDER BY requested_date";

        try (Connection connection = getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setInt(1, Status.PENDING_DELETION.ordinal());

            return toTenantDeletions(preparedStatement);
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    /**
     * Runs the given purge while a connection of its own holds the advisory lock of the tenant. PostgreSQL releases the
     * lock when that connection ends, also when the node dies.
     *
     * @return {@code false} if another connection holds the lock and nothing was run
     */
    public boolean runWithPurgeLock(String tenantId, Runnable runnable) {
        long lockKey = toLockKey(tenantId);

        try (Connection connection = getConnection()) {
            if (!executeLockFunction(connection, "SELECT pg_try_advisory_lock(?)", lockKey)) {
                return false;
            }

            try {
                runnable.run();
            } finally {
                releasePurgeLock(connection, tenantId, lockKey);
            }

            return true;
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    /**
     * Inserts a pending deletion, or renews one that was cancelled.
     *
     * @return {@code false} if the tenant is already pending deletion or purged
     */
    public boolean savePendingDeletion(
        String tenantId, String requestedBy, Instant requestedDate, Instant purgeAfter) {

        String sql = "INSERT INTO public.tenant_deletion " +
            "(tenant_id, status, requested_by, requested_date, purge_after) VALUES (?, ?, ?, ?, ?) " +
            "ON CONFLICT (tenant_id) DO UPDATE SET status = EXCLUDED.status, requested_by = EXCLUDED.requested_by, " +
            "requested_date = EXCLUDED.requested_date, purge_after = EXCLUDED.purge_after, teardown_date = NULL " +
            "WHERE tenant_deletion.status = ?";

        try (Connection connection = getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setString(1, tenantId);
            preparedStatement.setInt(2, Status.PENDING_DELETION.ordinal());
            preparedStatement.setString(3, requestedBy);
            preparedStatement.setObject(4, toLocalDateTime(requestedDate));
            preparedStatement.setObject(5, toLocalDateTime(purgeAfter));
            preparedStatement.setInt(6, Status.CANCELLED.ordinal());

            return preparedStatement.executeUpdate() == 1;
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    /**
     * @return {@code false} if the tenant is not pending deletion
     */
    public boolean updatePendingToPurged(String tenantId) {
        String sql = "UPDATE public.tenant_deletion SET status = ? WHERE tenant_id = ? AND status = ?";

        try (Connection connection = getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setInt(1, Status.PURGED.ordinal());
            preparedStatement.setString(2, tenantId);
            preparedStatement.setInt(3, Status.PENDING_DELETION.ordinal());

            return preparedStatement.executeUpdate() == 1;
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    public void updatePendingTeardownDate(String tenantId, Instant teardownDate) {
        String sql = "UPDATE public.tenant_deletion SET teardown_date = ? WHERE tenant_id = ? AND status = ?";

        try (Connection connection = getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setObject(1, toLocalDateTime(teardownDate));
            preparedStatement.setString(2, tenantId);
            preparedStatement.setInt(3, Status.PENDING_DELETION.ordinal());

            preparedStatement.executeUpdate();
        } catch (SQLException sqlException) {
            throw new RuntimeException(sqlException.getMessage(), sqlException);
        }
    }

    /**
     * Opens the connection for the {@code public} tenant. The connection of a tenant that is being deleted is refused,
     * and the check for that reads this table.
     */
    private Connection getConnection() {
        return TenantContext.callWithTenantId(TenantContext.DEFAULT_TENANT_ID, dataSource::getConnection);
    }

    private static boolean executeLockFunction(Connection connection, String sql, long lockKey) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(sql)) {
            preparedStatement.setLong(1, lockKey);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                return resultSet.next() && resultSet.getBoolean(1);
            }
        }
    }

    /**
     * Closes the physical connection when the lock cannot be released, because the pool would keep the connection, and
     * the lock with it.
     */
    private static void releasePurgeLock(Connection connection, String tenantId, long lockKey) throws SQLException {
        try {
            if (!executeLockFunction(connection, "SELECT pg_advisory_unlock(?)", lockKey)) {
                log.warn("The purge lock of tenant {} was lost before the purge ended", tenantId);
            }
        } catch (SQLException sqlException) {
            log.warn("Unable to release the purge lock of tenant {}", tenantId, sqlException);

            connection.abort(Runnable::run);
        }
    }

    private static Instant toInstant(LocalDateTime localDateTime) {
        return localDateTime.toInstant(ZoneOffset.UTC);
    }

    private static LocalDateTime toLocalDateTime(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static long toLockKey(String tenantId) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            byte[] digest = messageDigest.digest(("tenant_purge:" + tenantId).getBytes(StandardCharsets.UTF_8));

            return ByteBuffer.wrap(digest)
                .getLong();
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }

    private static List<TenantDeletion> toTenantDeletions(PreparedStatement preparedStatement) throws SQLException {
        List<TenantDeletion> tenantDeletions = new ArrayList<>();

        try (ResultSet resultSet = preparedStatement.executeQuery()) {
            while (resultSet.next()) {
                tenantDeletions.add(toTenantDeletion(resultSet));
            }
        }

        return tenantDeletions;
    }

    private static TenantDeletion toTenantDeletion(ResultSet resultSet) throws SQLException {
        Status[] statuses = Status.values();
        LocalDateTime teardownDate = resultSet.getObject("teardown_date", LocalDateTime.class);

        return new TenantDeletion(
            resultSet.getString("tenant_id"), statuses[resultSet.getInt("status")],
            resultSet.getString("requested_by"),
            toInstant(resultSet.getObject("requested_date", LocalDateTime.class)),
            toInstant(resultSet.getObject("purge_after", LocalDateTime.class)),
            teardownDate == null ? null : toInstant(teardownDate));
    }
}

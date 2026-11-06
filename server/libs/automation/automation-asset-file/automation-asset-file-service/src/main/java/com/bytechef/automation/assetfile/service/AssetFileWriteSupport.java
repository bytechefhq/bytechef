/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.assetfile.service;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.file.storage.AssetFileFileStorage;
import com.bytechef.automation.assetfile.util.AssetFileNameUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author Ivica Cardic
 */
@Service
@SuppressFBWarnings("EI2")
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
public class AssetFileWriteSupport {

    private static final Logger log = LoggerFactory.getLogger(AssetFileWriteSupport.class);

    private static final String LOCK_SQL =
        "SELECT pg_advisory_xact_lock(hashtext('asset_file'), hashtext(current_schema() || ':' || ?))";

    private final ApplicationProperties.AssetFile assetFileProperties;
    private final AssetFileService service;
    private final AssetFileFileStorage fileStorage;
    private final JdbcTemplate jdbcTemplate;
    private final AssetFileMetrics metrics;

    @SuppressFBWarnings("EI")
    AssetFileWriteSupport(
        ApplicationProperties applicationProperties,
        AssetFileService service,
        AssetFileFileStorage fileStorage,
        JdbcTemplate jdbcTemplate,
        AssetFileMetrics metrics) {

        this.assetFileProperties = applicationProperties.getAssetFile();
        this.service = service;
        this.fileStorage = fileStorage;
        this.jdbcTemplate = jdbcTemplate;
        this.metrics = metrics;
    }

    public static Environment toEnvironment(int environment) {
        Environment[] environments = Environment.values();

        if (environment < 0 || environment >= environments.length) {
            throw new IllegalArgumentException("Invalid environment: " + environment);
        }

        return environments[environment];
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockWorkspaceEnvironment(Long workspaceId, int environment) {
        jdbcTemplate.queryForList(LOCK_SQL, workspaceId + ":" + environment);
    }

    public String resolveUniqueName(Long workspaceId, int environment, String candidate) {
        return resolveUniqueName(workspaceId, environment, candidate, null);
    }

    public String resolveUniqueName(Long workspaceId, int environment, String candidate, @Nullable Long excludedId) {
        if (isNameFree(workspaceId, environment, candidate, excludedId)) {
            return candidate;
        }

        int suffix = 2;

        while (true) {
            String attempt = appendSuffix(candidate, suffix);

            if (isNameFree(workspaceId, environment, attempt, excludedId)) {
                return attempt;
            }

            suffix++;
        }
    }

    public void enforceWorkspaceQuota(Long workspaceId, int environment, long additionalBytes) {
        long limit = assetFileProperties.getPerWorkspaceTotalBytes();

        if (limit < 0) {
            return;
        }

        long current = service.sumSizeBytesByWorkspaceIdAndEnvironment(workspaceId, environment);

        if (current + additionalBytes > limit) {
            throw new AssetFileQuotaExceededException(
                "Workspace total %d would exceed limit %d".formatted(current + additionalBytes, limit),
                current + additionalBytes, limit);
        }
    }

    public Long resolveWorkspaceIdForFile(AssetFile assetFile) {
        Long workspaceId = assetFile.getWorkspaceId();

        if (workspaceId == null) {
            throw new IllegalStateException(
                "No workspace id set on asset file %d".formatted(assetFile.getId()));
        }

        return workspaceId;
    }

    public void safeDeleteAfterRollback(FileEntry stored, RuntimeException originalCause) {
        try {
            fileStorage.deleteFile(stored);
        } catch (RuntimeException cleanupException) {
            log.warn(
                "Failed to clean up orphaned blob after rollback (original cause: {})",
                originalCause.toString(), cleanupException);

            originalCause.addSuppressed(cleanupException);
        }
    }

    public void scheduleBlobDeleteAfterCommit(Long id, FileEntry fileEntry) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            deleteBlob(id, fileEntry);

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                deleteBlob(id, fileEntry);
            }
        });
    }

    private static String appendSuffix(String name, int suffix) {
        String suffixPart = "-" + suffix;
        int dotIndex = name.lastIndexOf('.');
        String baseName = dotIndex <= 0 ? name : name.substring(0, dotIndex);
        String extension = dotIndex <= 0 ? "" : name.substring(dotIndex);

        int maxBaseNameLength = AssetFileNameUtils.MAX_NAME_LENGTH - suffixPart.length() - extension.length();

        if (maxBaseNameLength < 1) {
            baseName = name;
            extension = "";
            maxBaseNameLength = AssetFileNameUtils.MAX_NAME_LENGTH - suffixPart.length();
        }

        if (baseName.length() > maxBaseNameLength) {
            baseName = baseName.substring(0, maxBaseNameLength);
        }

        return baseName + suffixPart + extension;
    }

    private boolean isNameFree(Long workspaceId, int environment, String name, @Nullable Long excludedId) {
        Optional<AssetFile> existing = service.fetchByWorkspaceIdAndEnvironmentAndName(workspaceId, environment, name);

        if (existing.isEmpty()) {
            return true;
        }

        AssetFile assetFile = existing.get();

        return Objects.equals(assetFile.getId(), excludedId);
    }

    private void deleteBlob(Long id, FileEntry fileEntry) {
        try {
            fileStorage.deleteFile(fileEntry);
        } catch (RuntimeException exception) {
            log.warn("Failed to delete blob for workspace file {}", id, exception);

            Class<? extends RuntimeException> exceptionClass = exception.getClass();

            metrics.recordBlobOrphan(exceptionClass.getSimpleName());
        }
    }
}

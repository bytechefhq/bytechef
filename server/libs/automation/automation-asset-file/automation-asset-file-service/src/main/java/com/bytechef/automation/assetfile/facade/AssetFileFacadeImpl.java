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

package com.bytechef.automation.assetfile.facade;

import com.bytechef.automation.assetfile.audit.AssetFileAuditEvents;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.file.storage.AssetFileFileStorage;
import com.bytechef.automation.assetfile.service.AssetFileMetrics;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.automation.assetfile.service.AssetFileVersionService;
import com.bytechef.automation.assetfile.service.AssetFileWriteSupport;
import com.bytechef.automation.assetfile.util.AssetFileNameUtils;
import com.bytechef.automation.assetfile.util.AssetFilePublicLinkTokenUtils;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
@SuppressFBWarnings("EI2")
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
public class AssetFileFacadeImpl implements AssetFileFacade {

    private static final Logger log = LoggerFactory.getLogger(AssetFileFacadeImpl.class);

    private final ApplicationProperties.AssetFile assetFileProperties;
    private final AssetFileService service;
    private final AssetFileFileStorage fileStorage;
    private final AssetFileMetrics metrics;
    private final AssetFileVersionService versionService;
    private final AssetFileSystemFacade assetFileSystemFacade;
    private final AssetFileTagService assetFileTagService;
    private final ObjectProvider<AssetFilePublicLinkGuard> publicLinkGuardProvider;
    private final AssetFileWriteSupport writeSupport;
    private final UserService userService;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public AssetFileFacadeImpl(
        ApplicationProperties applicationProperties,
        AssetFileService service,
        AssetFileFileStorage fileStorage,
        AssetFileMetrics metrics,
        AssetFileVersionService versionService,
        AssetFileSystemFacade assetFileSystemFacade,
        AssetFileTagService assetFileTagService,
        ObjectProvider<AssetFilePublicLinkGuard> publicLinkGuardProvider,
        AssetFileWriteSupport writeSupport,
        UserService userService,
        WorkspaceFacade workspaceFacade) {

        this.assetFileProperties = applicationProperties.getAssetFile();
        this.service = service;
        this.fileStorage = fileStorage;
        this.metrics = metrics;
        this.versionService = versionService;
        this.assetFileSystemFacade = assetFileSystemFacade;
        this.assetFileTagService = assetFileTagService;
        this.publicLinkGuardProvider = publicLinkGuardProvider;
        this.writeSupport = writeSupport;
        this.userService = userService;
        this.workspaceFacade = workspaceFacade;
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_CREATED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#result?.id"),
        @AuditData(key = "environmentId", value = "#environment"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'ASSET_FILE_CREATE')")
    public AssetFile createFromUpload(
        Long workspaceId, int environment, String filename, String contentType, InputStream data) {

        checkMembership(workspaceId);

        return assetFileSystemFacade.createFromUpload(workspaceId, environment, filename, contentType, data);
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_CREATED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#result?.id"),
        @AuditData(key = "environmentId", value = "#environment"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'ASSET_FILE_CREATE')")
    public AssetFile createFromAi(
        Long workspaceId, int environment, String filename, String contentType, String content) {

        checkMembership(workspaceId);

        Environment fileEnvironment = AssetFileWriteSupport.toEnvironment(environment);

        writeSupport.lockWorkspaceEnvironment(workspaceId, environment);

        String sanitized = writeSupport.resolveUniqueName(
            workspaceId, environment, AssetFileNameUtils.sanitize(filename));
        byte[] bytes = content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8);

        enforceSingleFileQuota(bytes.length);
        writeSupport.enforceWorkspaceQuota(workspaceId, environment, bytes.length);

        FileEntry stored = fileStorage.storeFile(sanitized, new ByteArrayInputStream(bytes));

        AssetFile assetFile = new AssetFile();

        assetFile.setName(sanitized);
        assetFile.setMimeType(contentType);
        assetFile.setSizeBytes(bytes.length);
        assetFile.setFile(stored);
        assetFile.setSource(AssetFileSource.AI_GENERATED);
        assetFile.setEnvironment(fileEnvironment);

        AssetFile saved;

        try {
            saved = service.create(assetFile, workspaceId);
        } catch (RuntimeException exception) {
            writeSupport.safeDeleteAfterRollback(stored, exception);

            throw exception;
        }

        metrics.recordCreate(AssetFileSource.AI_GENERATED, contentType);

        return saved;
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_CREATED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#result?.id"),
        @AuditData(key = "environmentId", value = "#environment"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'ASSET_FILE_CREATE')")
    public AssetFile createBinaryFromAi(
        Long workspaceId, int environment, String filename, String contentType, byte[] data) {

        checkMembership(workspaceId);

        Environment fileEnvironment = AssetFileWriteSupport.toEnvironment(environment);

        writeSupport.lockWorkspaceEnvironment(workspaceId, environment);

        String sanitized = writeSupport.resolveUniqueName(
            workspaceId, environment, AssetFileNameUtils.sanitize(filename));

        enforceSingleFileQuota(data.length);
        writeSupport.enforceWorkspaceQuota(workspaceId, environment, data.length);

        FileEntry stored = fileStorage.storeFile(sanitized, new ByteArrayInputStream(data));

        AssetFile assetFile = new AssetFile();

        assetFile.setName(sanitized);
        assetFile.setMimeType(contentType);
        assetFile.setSizeBytes(data.length);
        assetFile.setFile(stored);
        assetFile.setSource(AssetFileSource.AI_GENERATED);
        assetFile.setEnvironment(fileEnvironment);

        AssetFile saved;

        try {
            saved = service.create(assetFile, workspaceId);
        } catch (RuntimeException exception) {
            writeSupport.safeDeleteAfterRollback(stored, exception);

            throw exception;
        }

        metrics.recordCreate(AssetFileSource.AI_GENERATED, contentType);

        return saved;
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_DELETED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_DELETE')")
    public void delete(Long id) {
        checkMembershipOfOwner(id);

        AssetFile assetFile = service.findById(id);
        Long workspaceId = writeSupport.resolveWorkspaceIdForFile(assetFile);

        assetFileSystemFacade.deleteInWorkspace(id, workspaceId, (int) assetFile.getEnvironmentId());
    }

    @Override
    public long getMaxFileSizeBytes() {
        return assetFileProperties.getMaxFileSizeBytes();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_VIEW')")
    @Transactional(readOnly = true)
    public InputStream downloadContent(Long id) {
        checkMembershipOfOwner(id);

        AssetFile assetFile = service.fetchById(id)
            .orElseThrow(() -> new AssetFileNotFoundException("Asset file %d not found".formatted(id)));
        Long workspaceId = writeSupport.resolveWorkspaceIdForFile(assetFile);

        return assetFileSystemFacade.downloadContentInWorkspace(id, workspaceId, (int) assetFile.getEnvironmentId());
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_VIEW')")
    @Transactional(readOnly = true)
    public InputStream downloadVersionContent(Long id, Long versionId) {
        checkMembershipOfOwner(id);

        AssetFileVersion version = getVersion(id, versionId);

        return fileStorage.getInputStream(version.getFile());
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'ASSET_FILE_VIEW')")
    @Transactional(readOnly = true)
    public List<AssetFile> findAllByWorkspaceIdAndEnvironment(
        Long workspaceId, int environment, List<Long> tagIds) {

        checkMembership(workspaceId);

        return assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, environment, tagIds);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_VIEW')")
    @Transactional(readOnly = true)
    public AssetFile findById(Long id) {
        checkMembershipOfOwner(id);

        return service.findById(id);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'ASSET_FILE_VIEW')")
    @Transactional(readOnly = true)
    public AssetFile findByIdInWorkspace(Long id, Long workspaceId) {
        checkMembership(workspaceId);

        return assetFileSystemFacade.findByIdInWorkspace(id, workspaceId);
    }

    @Override
    public void recordStreamFailure(String reason) {
        metrics.recordStreamFailure(reason);
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_RENAMED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#id"),
        @AuditData(key = "name", value = "#result?.name")
    })
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_EDIT')")
    public AssetFile rename(Long id, String newName) {
        checkMembershipOfOwner(id);

        AssetFile assetFile = service.findById(id);
        Long workspaceId = writeSupport.resolveWorkspaceIdForFile(assetFile);

        return assetFileSystemFacade.renameInWorkspace(id, workspaceId, (int) assetFile.getEnvironmentId(), newName);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_EDIT')")
    public AssetFile updateDescription(Long id, String description) {
        checkMembershipOfOwner(id);

        AssetFile assetFile = service.findById(id);

        assetFile.setDescription(description);

        return service.update(assetFile);
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_CLONED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#result?.id"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "sourceAssetFileId", value = "#id"),
        @AuditData(key = "targetEnvironmentId", value = "#targetEnvironmentId"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'ASSET_FILE_CREATE') and hasPermission(#id, 'AssetFile', 'ASSET_FILE_VIEW')")
    public AssetFile cloneToEnvironment(
        Long id, Long workspaceId, int targetEnvironmentId, String newName) {

        checkMembership(workspaceId);

        Environment[] environments = Environment.values();

        if (targetEnvironmentId < 0 || targetEnvironmentId >= environments.length) {
            throw new IllegalArgumentException("Invalid targetEnvironmentId: " + targetEnvironmentId);
        }

        AssetFile source = assetFileSystemFacade.findByIdInWorkspace(id, workspaceId);

        writeSupport.lockWorkspaceEnvironment(workspaceId, targetEnvironmentId);

        String requestedName = StringUtils.isNotBlank(newName) ? newName : source.getName();
        String sanitized = writeSupport.resolveUniqueName(
            workspaceId, targetEnvironmentId, AssetFileNameUtils.sanitize(requestedName));

        byte[] bytes = readAllFromStorage(source.getFile());

        enforceSingleFileQuota(bytes.length);
        writeSupport.enforceWorkspaceQuota(workspaceId, targetEnvironmentId, bytes.length);

        FileEntry stored = fileStorage.storeFile(sanitized, new ByteArrayInputStream(bytes));

        AssetFile clone = new AssetFile();

        clone.setName(sanitized);
        clone.setMimeType(source.getMimeType());
        clone.setSizeBytes(bytes.length);
        clone.setFile(stored);
        clone.setSource(AssetFileSource.USER_UPLOAD);
        clone.setEnvironment(environments[targetEnvironmentId]);
        clone.setDescription(source.getDescription());

        AssetFile saved;

        try {
            saved = service.create(clone, workspaceId);
        } catch (RuntimeException exception) {
            writeSupport.safeDeleteAfterRollback(stored, exception);

            throw exception;
        }

        metrics.recordCreate(AssetFileSource.USER_UPLOAD, source.getMimeType());

        return saved;
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_CONTENT_UPDATED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_EDIT')")
    public AssetFile updateContent(Long id, String contentType, InputStream data) {
        checkMembershipOfOwner(id);

        AssetFile assetFile = service.findById(id);
        Long workspaceId = writeSupport.resolveWorkspaceIdForFile(assetFile);

        return assetFileSystemFacade.updateContentInWorkspace(id, workspaceId, (int) assetFile.getEnvironmentId(),
            contentType, data);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_VIEW')")
    @Transactional(readOnly = true)
    public List<AssetFileVersion> getVersions(Long id) {
        checkMembershipOfOwner(id);

        return versionService.findAllByAssetFileId(id);
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_VERSION_RESTORED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#id"),
        @AuditData(key = "versionId", value = "#versionId")
    })
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_EDIT')")
    public AssetFile restoreVersion(Long id, Long versionId) {
        checkMembershipOfOwner(id);

        AssetFile assetFile = service.findById(id);

        AssetFileVersion version = getVersion(id, versionId);

        byte[] bytes = readAllFromStorage(version.getFile());

        enforceSingleFileQuota(bytes.length);

        return updateContentInternal(assetFile, version.getMimeType(), bytes);
    }

    private AssetFileVersion getVersion(Long id, Long versionId) {
        return versionService.fetchAssetFileVersion(versionId)
            .filter(candidate -> Objects.equals(candidate.getAssetFileId(), id))
            .orElseThrow(() -> new AssetFileNotFoundException(
                "Asset file version %d not found for asset file %d".formatted(versionId, id)));
    }

    private AssetFile updateContentInternal(AssetFile assetFile, String mimeType, byte[] bytes) {
        Long workspaceId = writeSupport.resolveWorkspaceIdForFile(assetFile);
        int environment = (int) assetFile.getEnvironmentId();

        writeSupport.lockWorkspaceEnvironment(workspaceId, environment);

        long delta = bytes.length - assetFile.getSizeBytes();

        if (delta > 0) {
            writeSupport.enforceWorkspaceQuota(workspaceId, environment, delta);
        }

        FileEntry previousFile = assetFile.getFile();
        String previousMimeType = assetFile.getMimeType();
        long previousSizeBytes = assetFile.getSizeBytes();

        FileEntry stored = fileStorage.storeFile(assetFile.getName(), new ByteArrayInputStream(bytes));

        assetFile.setFile(stored);
        assetFile.setMimeType(mimeType);
        assetFile.setSizeBytes(bytes.length);

        AssetFile saved;

        try {
            saved = service.update(assetFile);

            if (previousFile != null) {
                snapshotVersion(saved.getId(), previousFile, previousMimeType, previousSizeBytes);
                pruneVersions(saved.getId());
            }
        } catch (RuntimeException exception) {
            writeSupport.safeDeleteAfterRollback(stored, exception);

            throw exception;
        }

        return saved;
    }

    private void snapshotVersion(Long assetFileId, FileEntry file, String mimeType, long sizeBytes) {
        AssetFileVersion version = new AssetFileVersion();

        version.setAssetFileId(assetFileId);
        version.setFile(file);
        version.setMimeType(mimeType);
        version.setSizeBytes(sizeBytes);

        versionService.create(version);
    }

    private void pruneVersions(Long assetFileId) {
        int maxVersions = assetFileProperties.getMaxVersionsPerFile();

        if (maxVersions < 0) {
            return;
        }

        List<AssetFileVersion> versions = versionService.findAllByAssetFileId(assetFileId);

        if (versions.size() <= maxVersions) {
            return;
        }

        for (AssetFileVersion excess : versions.subList(maxVersions, versions.size())) {
            versionService.delete(excess.getId());

            writeSupport.scheduleBlobDeleteAfterCommit(assetFileId, excess.getFile());
        }
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_PUBLIC_LINK_ENABLED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_EDIT')")
    public String enablePublicLink(Long id) {
        ApplicationProperties.AssetFile.Sharing sharing = assetFileProperties.getSharing();

        if (!sharing.isPublicLinkEnabled()) {
            throw new IllegalStateException("Public link sharing is disabled by the operator");
        }

        checkMembershipOfOwner(id);

        publicLinkGuardProvider.orderedStream()
            .forEach(publicLinkGuard -> publicLinkGuard.checkPublicLinkAllowed(id));

        AssetFile assetFile = service.findById(id);

        String existingToken = assetFile.getPublicLinkToken();

        if (existingToken != null) {
            return existingToken;
        }

        String token = AssetFilePublicLinkTokenUtils.generateToken();

        assetFile.setPublicLinkToken(token);

        service.update(assetFile);

        return token;
    }

    @Override
    @Audited(event = AssetFileAuditEvents.ASSET_FILE_PUBLIC_LINK_DISABLED, platform = PlatformType.AUTOMATION, data = {
        @AuditData(key = "assetFileId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_EDIT')")
    public void disablePublicLink(Long id) {
        checkMembershipOfOwner(id);

        AssetFile assetFile = service.findById(id);

        if (assetFile.getPublicLinkToken() == null) {
            return;
        }

        assetFile.setPublicLinkToken(null);

        service.update(assetFile);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tag> getAssetFileTags(AssetFile assetFile) {
        List<Long> tagIds = assetFile.getTagIds();

        if (CollectionUtils.isEmpty(tagIds)) {
            return List.of();
        }

        return assetFileTagService.getTags(tagIds);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'ASSET_FILE_VIEW')")
    @Transactional(readOnly = true)
    public List<Tag> getTags(Long workspaceId) {
        checkMembership(workspaceId);

        return assetFileTagService.getAllTags(workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AssetFile', 'ASSET_FILE_EDIT')")
    public AssetFile updateTags(Long id, List<Tag> tags) {
        checkMembershipOfOwner(id);

        assetFileTagService.updateTags(id, tags);

        return service.findById(id);
    }

    private void enforceSingleFileQuota(long bytes) {
        long limit = assetFileProperties.getMaxFileSizeBytes();

        if (limit >= 0 && bytes > limit) {
            throw new AssetFileQuotaExceededException(
                "File size %d exceeds per-file limit %d".formatted(bytes, limit), bytes, limit);
        }
    }

    private byte[] readAllFromStorage(FileEntry fileEntry) {
        try (InputStream inputStream = fileStorage.getInputStream(fileEntry)) {
            return inputStream.readAllBytes();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private boolean isMember(@Nullable Long userId, @Nullable Long workspaceId) {
        if (userId == null || workspaceId == null) {
            return false;
        }

        List<Workspace> workspaces = workspaceFacade.getUserWorkspaces(userId);

        return workspaces.stream()
            .map(Workspace::getId)
            .anyMatch(id -> Objects.equals(id, workspaceId));
    }

    private @Nullable Long fetchCurrentUserId() {
        return userService.fetchCurrentUser()
            .map(User::getId)
            .orElse(null);
    }

    private void checkMembership(@Nullable Long workspaceId) {
        Long userId = workspaceId == null ? null : fetchCurrentUserId();

        if (!isMember(userId, workspaceId)) {
            log.warn(
                "AssetFileFacade denying access (security-audit event): user {} attempted to access workspace {} they "
                    + "are not a member of",
                userId, workspaceId);

            throw new AccessDeniedException("Workspace is not accessible to the current user");
        }
    }

    private Long resolveOwningWorkspaceId(Long id) {
        AssetFile assetFile;

        try {
            assetFile = service.findById(id);
        } catch (IllegalArgumentException exception) {
            throw new AssetFileNotFoundException("Asset file %d not found".formatted(id));
        }

        Long workspaceId = assetFile.getWorkspaceId();

        if (workspaceId == null) {
            throw new AssetFileNotFoundException("Asset file %d not found".formatted(id));
        }

        return workspaceId;
    }

    private void checkMembershipOfOwner(Long id) {
        Long owningWorkspaceId = resolveOwningWorkspaceId(id);
        Long userId = fetchCurrentUserId();

        if (!isMember(userId, owningWorkspaceId)) {
            log.warn(
                "AssetFileFacade returning not-found (security-audit event): user {} attempted to access asset file "
                    + "{} owned by a workspace they are not a member of",
                userId, id);

            throw new AssetFileNotFoundException("Asset file %d not found".formatted(id));
        }
    }
}

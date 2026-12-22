/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The management view of an app and its instances.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AppDTO(
    long id, String uuid, String name, @Nullable String description, long projectId, long workspaceId,
    AppKind kind, long ownerUserId,
    @Nullable Long categoryId, List<Long> tagIds, boolean hasIcon, AppStatus status,
    boolean portalDiscoverable, List<AppInstanceDTO> instances, String createdBy, Instant createdDate,
    String lastModifiedBy, Instant lastModifiedDate, int version) {

    public static AppDTO of(App app, List<AppInstanceDTO> instances) {
        return new AppDTO(
            app.getId(), app.getUuid(), app.getName(), app.getDescription(), app.getProjectId(),
            app.getWorkspaceId(), app.getKind(),
            app.getOwnerUserId(), app.getCategoryId(), app.getTagIds(), app.getIcon() != null, app.getStatus(),
            app.isPortalDiscoverable(), List.copyOf(instances), app.getCreatedBy(),
            app.getCreatedDate(),
            app.getLastModifiedBy(), app.getLastModifiedDate(), app.getVersion());
    }
}

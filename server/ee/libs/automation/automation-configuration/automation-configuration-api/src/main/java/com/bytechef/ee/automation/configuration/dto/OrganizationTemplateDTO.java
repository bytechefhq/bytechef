/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.dto;

import com.bytechef.automation.configuration.domain.TemplateType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record OrganizationTemplateDTO(
    String uuid, TemplateType type, String name, String description, List<String> categories,
    List<String> componentNames, int workflowCount, @Nullable Long sourceProjectId, @Nullable String sourceProjectName,
    @Nullable Long sourceWorkspaceId, @Nullable String sourceWorkspaceName, @Nullable String sourceWorkflowUuid,
    int sourceProjectVersion, @Nullable Integer sourceLastPublishedVersion, boolean republishable,
    Instant snapshotDate, @Nullable String createdBy, Instant lastModifiedDate) {
}

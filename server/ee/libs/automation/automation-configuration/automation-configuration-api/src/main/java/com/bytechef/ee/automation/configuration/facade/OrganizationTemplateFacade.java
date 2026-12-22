/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.ee.automation.configuration.dto.OrganizationTemplateDTO;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface OrganizationTemplateFacade {

    @Nullable
    OrganizationTemplateDTO fetchOrganizationTemplateBySource(
        TemplateType type, long projectId, @Nullable String workflowUuid);

    OrganizationTemplateDTO getOrganizationTemplate(String uuid);

    List<OrganizationTemplateDTO> getOrganizationTemplates(
        TemplateType type, @Nullable String query, @Nullable String category);

    @Nullable
    String getPublishRefusalReason(TemplateType type, long projectId, @Nullable String workflowUuid);

    String publishProject(long projectId, String name, String description, List<String> categories);

    String publishWorkflow(
        long projectId, String workflowUuid, String name, String description, List<String> categories);

    void republishOrganizationTemplate(String uuid);

    void unpublishOrganizationTemplate(String uuid);

    void updateOrganizationTemplate(String uuid, String name, String description, List<String> categories);
}

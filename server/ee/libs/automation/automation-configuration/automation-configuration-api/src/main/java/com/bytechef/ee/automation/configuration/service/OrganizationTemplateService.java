/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface OrganizationTemplateService {

    OrganizationTemplate create(OrganizationTemplate organizationTemplate, byte[] data);

    void delete(long id);

    Optional<OrganizationTemplate> fetchBySource(
        TemplateType type, long sourceProjectId, @Nullable UUID sourceWorkflowUuid);

    Optional<OrganizationTemplate> fetchOrganizationTemplate(UUID uuid);

    OrganizationTemplate getOrganizationTemplate(UUID uuid);

    List<OrganizationTemplate> getOrganizationTemplates(TemplateType type);

    byte[] getTemplateData(OrganizationTemplate organizationTemplate);

    OrganizationTemplate replaceSnapshot(
        long id, byte[] data, int sourceProjectVersion, List<String> componentNames, int workflowCount);

    OrganizationTemplate updateDetails(
        long id, String name, @Nullable String description, @Nullable List<String> categories);
}

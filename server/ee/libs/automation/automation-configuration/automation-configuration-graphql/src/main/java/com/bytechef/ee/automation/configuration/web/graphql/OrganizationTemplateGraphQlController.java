/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.ee.automation.configuration.dto.OrganizationTemplateDTO;
import com.bytechef.ee.automation.configuration.facade.OrganizationTemplateFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class OrganizationTemplateGraphQlController {

    private final OrganizationTemplateFacade organizationTemplateFacade;

    @SuppressFBWarnings("EI")
    public OrganizationTemplateGraphQlController(OrganizationTemplateFacade organizationTemplateFacade) {
        this.organizationTemplateFacade = organizationTemplateFacade;
    }

    @QueryMapping
    public List<OrganizationTemplateDTO> organizationTemplates(
        @Argument TemplateType type, @Argument @Nullable String query, @Argument @Nullable String category) {

        return organizationTemplateFacade.getOrganizationTemplates(type, query, category);
    }

    @QueryMapping
    public OrganizationTemplateDTO organizationTemplate(@Argument String uuid) {
        return organizationTemplateFacade.getOrganizationTemplate(uuid);
    }

    @QueryMapping
    public @Nullable OrganizationTemplateDTO organizationTemplateBySource(
        @Argument TemplateType type, @Argument long projectId, @Argument @Nullable String workflowUuid) {

        return organizationTemplateFacade.fetchOrganizationTemplateBySource(type, projectId, workflowUuid);
    }

    @QueryMapping
    public @Nullable String organizationTemplatePublishRefusal(
        @Argument TemplateType type, @Argument long projectId, @Argument @Nullable String workflowUuid) {

        return organizationTemplateFacade.getPublishRefusalReason(type, projectId, workflowUuid);
    }

    @MutationMapping
    public String publishProjectOrganizationTemplate(
        @Argument long projectId, @Argument String name, @Argument String description,
        @Argument List<String> categories) {

        return organizationTemplateFacade.publishProject(projectId, name, description, categories);
    }

    @MutationMapping
    public String publishWorkflowOrganizationTemplate(
        @Argument long projectId, @Argument String workflowUuid, @Argument String name,
        @Argument String description, @Argument List<String> categories) {

        return organizationTemplateFacade.publishWorkflow(projectId, workflowUuid, name, description, categories);
    }

    @MutationMapping
    public boolean updateOrganizationTemplate(
        @Argument String uuid, @Argument String name, @Argument String description,
        @Argument List<String> categories) {

        organizationTemplateFacade.updateOrganizationTemplate(uuid, name, description, categories);

        return true;
    }

    @MutationMapping
    public boolean republishOrganizationTemplate(@Argument String uuid) {
        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        return true;
    }

    @MutationMapping
    public boolean unpublishOrganizationTemplate(@Argument String uuid) {
        organizationTemplateFacade.unpublishOrganizationTemplate(uuid);

        return true;
    }

    @SchemaMapping(typeName = "OrganizationTemplate", field = "snapshotDate")
    public long snapshotDate(OrganizationTemplateDTO organizationTemplate) {
        Instant snapshotDate = organizationTemplate.snapshotDate();

        return snapshotDate.toEpochMilli();
    }

    @SchemaMapping(typeName = "OrganizationTemplate", field = "lastModifiedDate")
    public long lastModifiedDate(OrganizationTemplateDTO organizationTemplate) {
        Instant lastModifiedDate = organizationTemplate.lastModifiedDate();

        return lastModifiedDate.toEpochMilli();
    }
}

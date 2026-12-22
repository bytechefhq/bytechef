/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.dto.OrganizationTemplateContentDTO;
import com.bytechef.automation.configuration.facade.OrganizationTemplateReader;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.service.OrganizationTemplateService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class OrganizationTemplateReaderImpl implements OrganizationTemplateReader {

    private final OrganizationTemplateService organizationTemplateService;

    @SuppressFBWarnings("EI")
    public OrganizationTemplateReaderImpl(OrganizationTemplateService organizationTemplateService) {
        this.organizationTemplateService = organizationTemplateService;
    }

    @Override
    @PreAuthorize("isAuthenticated() and isPlatformUser() and !isApiKeyBound()")
    public Optional<OrganizationTemplateContentDTO> fetchOrganizationTemplateContent(UUID uuid, TemplateType type) {
        return organizationTemplateService.fetchOrganizationTemplate(uuid)
            .filter(organizationTemplate -> organizationTemplate.getType() == type)
            .map(this::toOrganizationTemplateContentDTO);
    }

    private OrganizationTemplateContentDTO toOrganizationTemplateContentDTO(OrganizationTemplate organizationTemplate) {
        return new OrganizationTemplateContentDTO(
            organizationTemplate.getName(), organizationTemplate.getDescription(),
            organizationTemplate.getCategories(), organizationTemplateService.getTemplateData(organizationTemplate),
            organizationTemplate.getSnapshotDate(), organizationTemplate.getSourceProjectVersion());
    }
}

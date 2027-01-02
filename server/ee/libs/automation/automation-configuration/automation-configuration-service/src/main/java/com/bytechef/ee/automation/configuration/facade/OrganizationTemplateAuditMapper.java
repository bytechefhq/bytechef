/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.service.OrganizationTemplateService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class OrganizationTemplateAuditMapper implements AuditMapper {

    private final OrganizationTemplateService organizationTemplateService;

    @SuppressFBWarnings("EI")
    public OrganizationTemplateAuditMapper(OrganizationTemplateService organizationTemplateService) {
        this.organizationTemplateService = organizationTemplateService;
    }

    @Override
    public @Nullable Object capture(AuditInvocation auditInvocation) {
        UUID uuid;

        try {
            uuid = UUID.fromString((String) auditInvocation.requireArgument("uuid"));
        } catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }

        return organizationTemplateService.fetchOrganizationTemplate(uuid)
            .orElse(null);
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put("templateUuid", String.valueOf(auditInvocation.requireArgument("uuid")));

        if (auditInvocation.captured() instanceof OrganizationTemplate organizationTemplate) {
            TemplateType type = organizationTemplate.getType();

            data.put("type", type.name());

            Long sourceProjectId = organizationTemplate.getSourceProjectId();

            if (sourceProjectId != null) {
                data.put("sourceProjectId", String.valueOf(sourceProjectId));
            }
        }

        return data;
    }
}

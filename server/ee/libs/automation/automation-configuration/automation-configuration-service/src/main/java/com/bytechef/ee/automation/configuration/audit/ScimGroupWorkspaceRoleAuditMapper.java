/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.audit;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ScimGroupWorkspaceRoleAuditMapper implements AuditMapper {

    private final ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository;

    @SuppressFBWarnings("EI")
    public ScimGroupWorkspaceRoleAuditMapper(ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository) {
        this.scimGroupWorkspaceRoleRepository = scimGroupWorkspaceRoleRepository;
    }

    @Override
    public @Nullable Object capture(AuditInvocation auditInvocation) {
        return describeAll(
            scimGroupWorkspaceRoleRepository.findAllByIdentityProviderIdOrderByPosition(
                (Long) auditInvocation.requireArgument("identityProviderId")));
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put("identityProviderId", String.valueOf(auditInvocation.argument("identityProviderId")));

        if (auditInvocation.captured() instanceof List<?> previousLinks) {
            data.put("previousLinks", AuditValues.joinBounded(previousLinks));
            data.put("previousLinkCount", String.valueOf(previousLinks.size()));
        }

        if (auditInvocation.result() instanceof List<?> links) {
            data.put("links", AuditValues.joinBounded(describeAll(links)));
            data.put("linkCount", String.valueOf(links.size()));
        }

        return data;
    }

    private static List<String> describeAll(List<?> links) {
        return links.stream()
            .map(ScimGroupWorkspaceRole.class::cast)
            .map(link -> link.getScimGroupId() + ":" + link.getWorkspaceId() + ":" +
                AuditRoles.describe(link.getWorkspaceRole(), link.getCustomRoleId()))
            .toList();
    }
}

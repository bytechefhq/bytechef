/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.ee.automation.configuration.audit.ScimGroupWorkspaceRoleAuditEvents;
import com.bytechef.ee.automation.configuration.audit.ScimGroupWorkspaceRoleAuditMapper;
import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.dto.ScimGroupWorkspaceRoleInputDTO;
import com.bytechef.ee.automation.configuration.service.ScimGroupWorkspaceRoleService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class ScimGroupWorkspaceRoleFacadeImpl implements ScimGroupWorkspaceRoleFacade {

    private final ScimGroupWorkspaceRoleService scimGroupWorkspaceRoleService;

    @SuppressFBWarnings("EI")
    public ScimGroupWorkspaceRoleFacadeImpl(ScimGroupWorkspaceRoleService scimGroupWorkspaceRoleService) {
        this.scimGroupWorkspaceRoleService = scimGroupWorkspaceRoleService;
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<ScimGroupWorkspaceRole> getLinks(long identityProviderId) {
        return scimGroupWorkspaceRoleService.getLinks(identityProviderId);
    }

    @Override
    @Audited(
        event = ScimGroupWorkspaceRoleAuditEvents.SCIM_GROUP_WORKSPACE_ROLES_UPDATED,
        mapper = ScimGroupWorkspaceRoleAuditMapper.class)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<ScimGroupWorkspaceRole> saveLinks(
        long identityProviderId, List<ScimGroupWorkspaceRoleInputDTO> links) {

        return scimGroupWorkspaceRoleService.saveLinks(identityProviderId, links);
    }
}

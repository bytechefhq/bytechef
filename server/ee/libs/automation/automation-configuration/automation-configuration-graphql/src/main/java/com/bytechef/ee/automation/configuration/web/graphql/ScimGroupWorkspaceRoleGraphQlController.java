/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.dto.ScimGroupWorkspaceRoleInputDTO;
import com.bytechef.ee.automation.configuration.facade.ScimGroupWorkspaceRoleFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ScimGroupWorkspaceRoleGraphQlController {

    private final ScimGroupWorkspaceRoleFacade scimGroupWorkspaceRoleFacade;

    @SuppressFBWarnings("EI")
    public ScimGroupWorkspaceRoleGraphQlController(ScimGroupWorkspaceRoleFacade scimGroupWorkspaceRoleFacade) {
        this.scimGroupWorkspaceRoleFacade = scimGroupWorkspaceRoleFacade;
    }

    @MutationMapping
    public List<ScimGroupWorkspaceRole> saveScimGroupWorkspaceRoles(
        @Argument long identityProviderId, @Argument List<ScimGroupWorkspaceRoleInputDTO> links) {

        return scimGroupWorkspaceRoleFacade.saveLinks(identityProviderId, links);
    }

    @QueryMapping
    public List<ScimGroupWorkspaceRole> scimGroupWorkspaceRoles(@Argument long identityProviderId) {
        return scimGroupWorkspaceRoleFacade.getLinks(identityProviderId);
    }
}

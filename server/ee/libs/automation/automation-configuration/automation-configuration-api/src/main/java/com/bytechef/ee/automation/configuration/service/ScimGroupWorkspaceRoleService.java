/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.dto.ScimGroupWorkspaceRoleInputDTO;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ScimGroupWorkspaceRoleService {

    List<ScimGroupWorkspaceRole> getLinks(long identityProviderId);

    List<ScimGroupWorkspaceRole> saveLinks(long identityProviderId, List<ScimGroupWorkspaceRoleInputDTO> links);
}

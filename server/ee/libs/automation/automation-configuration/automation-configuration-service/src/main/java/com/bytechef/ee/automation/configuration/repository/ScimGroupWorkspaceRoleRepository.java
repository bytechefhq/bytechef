/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.repository;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
@ConditionalOnEEVersion
public interface ScimGroupWorkspaceRoleRepository extends ListCrudRepository<ScimGroupWorkspaceRole, Long> {

    long countByCustomRoleId(long customRoleId);

    List<ScimGroupWorkspaceRole> findAllByIdentityProviderIdOrderByPosition(long identityProviderId);
}

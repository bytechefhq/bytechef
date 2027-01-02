/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.repository;

import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
@ConditionalOnEEVersion
public interface OrganizationTemplateRepository extends ListCrudRepository<OrganizationTemplate, Long> {

    List<OrganizationTemplate> findAllByTypeOrderByName(String type);

    Optional<OrganizationTemplate> findByTypeAndSourceProjectId(String type, long sourceProjectId);

    Optional<OrganizationTemplate> findByTypeAndSourceProjectIdAndSourceWorkflowUuid(
        String type, long sourceProjectId, UUID sourceWorkflowUuid);

    Optional<OrganizationTemplate> findByUuid(UUID uuid);
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.usage.repository;

import com.bytechef.ee.embedded.ai.usage.domain.ConnectedUserAiUsage;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface ConnectedUserAiUsageRepository extends ListCrudRepository<ConnectedUserAiUsage, Long> {
}

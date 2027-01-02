/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AppBuilderPlanRepository extends ListCrudRepository<AppBuilderPlan, Long> {

    List<AppBuilderPlan> findAllByAppIdIn(Collection<Long> appIds);

    Optional<AppBuilderPlan> findByAppId(long appId);
}

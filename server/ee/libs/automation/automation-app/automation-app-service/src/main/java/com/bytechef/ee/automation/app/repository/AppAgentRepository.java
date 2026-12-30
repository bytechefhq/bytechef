/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppAgent;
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
public interface AppAgentRepository extends ListCrudRepository<AppAgent, Long> {

    List<AppAgent> findAllByAppInstanceIdOrderById(long appInstanceId);

    List<AppAgent> findAllByAppInstanceIdAndAgentKeyOrderById(long appInstanceId, String agentKey);

    Optional<AppAgent> findByAppInstanceIdAndAgentKeyAndNeedHash(
        long appInstanceId, String agentKey, String needHash);
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.repository;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import java.util.List;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AiAgentEvalScenarioRepository extends ListCrudRepository<AiAgentEvalScenario, Long> {

    List<AiAgentEvalScenario> findByAgentEvalTestId(long agentEvalTestId);
}

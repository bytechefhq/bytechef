/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.repository;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import java.util.List;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AiAgentJudgeRepository extends ListCrudRepository<AiAgentJudge, Long> {

    List<AiAgentJudge> findByWorkflowId(String workflowId);

    List<AiAgentJudge> findByWorkflowIdAndWorkflowNodeName(String workflowId, String workflowNodeName);
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.ai.skill.event;

import com.bytechef.platform.ai.skill.service.AiSkillVersionCleaner;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AiSkillWorkflowPreDeleteListener implements WorkflowPreDeleteListener {

    private final AiSkillVersionCleaner aiSkillVersionCleaner;

    @SuppressFBWarnings("EI")
    public AiSkillWorkflowPreDeleteListener(AiSkillVersionCleaner aiSkillVersionCleaner) {
        this.aiSkillVersionCleaner = aiSkillVersionCleaner;
    }

    @Override
    public void onWorkflowPreDelete(String workflowId) {
        aiSkillVersionCleaner.release(List.of(workflowId));
    }
}

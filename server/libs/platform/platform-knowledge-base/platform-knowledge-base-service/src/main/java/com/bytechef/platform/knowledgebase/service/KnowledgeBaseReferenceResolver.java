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

package com.bytechef.platform.knowledgebase.service;

import com.bytechef.definition.BaseProperty.ResourceType;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.workflow.validator.ResourceReferenceResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "bytechef.ai.knowledge-base", name = "enabled", havingValue = "true")
public class KnowledgeBaseReferenceResolver implements ResourceReferenceResolver {

    private final KnowledgeBaseService knowledgeBaseService;

    @SuppressFBWarnings("EI")
    public KnowledgeBaseReferenceResolver(KnowledgeBaseService knowledgeBaseService) {
        this.knowledgeBaseService = knowledgeBaseService;
    }

    @Override
    public ResourceType getResourceType() {
        return ResourceType.KNOWLEDGE_BASE;
    }

    @Override
    @Nullable
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public String findProblem(String reference, long environmentId, @Nullable String workflowId) {
        Optional<KnowledgeBase> knowledgeBaseOptional = knowledgeBaseService.fetchKnowledgeBase(
            reference, (int) environmentId);

        if (knowledgeBaseOptional.isPresent()) {
            return null;
        }

        return "Knowledge base '" + reference + "' does not exist in this environment";
    }
}

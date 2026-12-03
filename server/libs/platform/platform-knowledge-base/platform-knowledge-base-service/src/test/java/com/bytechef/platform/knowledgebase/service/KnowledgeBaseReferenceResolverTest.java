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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.definition.BaseProperty.ResourceType;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class KnowledgeBaseReferenceResolverTest {

    private final KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
    private final KnowledgeBaseReferenceResolver resolver = new KnowledgeBaseReferenceResolver(knowledgeBaseService);

    @Test
    void resourceTypeIsKnowledgeBase() {
        assertEquals(ResourceType.KNOWLEDGE_BASE, resolver.getResourceType());
    }

    @Test
    void existingKnowledgeBaseInEnvironmentResolves() {
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", 1)).thenReturn(Optional.of(new KnowledgeBase()));

        assertNull(resolver.findProblem("Docs", 1L, "workflow-1"));
    }

    @Test
    void knowledgeBaseMissingInEnvironmentIsReported() {
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", 1)).thenReturn(Optional.empty());

        assertEquals(
            "Knowledge base 'Docs' does not exist in this environment", resolver.findProblem("Docs", 1L, "workflow-1"));
    }
}

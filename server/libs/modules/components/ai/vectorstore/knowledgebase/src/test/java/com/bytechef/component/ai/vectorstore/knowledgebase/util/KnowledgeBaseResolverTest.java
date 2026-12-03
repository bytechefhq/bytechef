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

package com.bytechef.component.ai.vectorstore.knowledgebase.util;

import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_NAME;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.QUERY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class KnowledgeBaseResolverTest {

    private static final long PRODUCTION_ID = Environment.PRODUCTION.ordinal();

    private final KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);

    @AfterEach
    void afterEach() {
        EnvironmentContext.clear();
    }

    @Test
    void testResolveByNameInEnvironment() {
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.PRODUCTION.ordinal()))
            .thenReturn(Optional.of(knowledgeBase(20L, "Docs")));

        long knowledgeBaseId = KnowledgeBaseResolver.resolveKnowledgeBaseId(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs")), PRODUCTION_ID, knowledgeBaseService);

        assertThat(knowledgeBaseId).isEqualTo(20L);
    }

    @Test
    void testResolveLegacyIdByName() {
        when(knowledgeBaseService.getKnowledgeBase(10L)).thenReturn(knowledgeBase(10L, "Docs"));
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.PRODUCTION.ordinal()))
            .thenReturn(Optional.of(knowledgeBase(20L, "Docs")));

        long knowledgeBaseId = KnowledgeBaseResolver.resolveKnowledgeBaseId(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_ID, 10L)), PRODUCTION_ID, knowledgeBaseService);

        assertThat(knowledgeBaseId).isEqualTo(20L);
    }

    @Test
    void testNamePreferredOverLegacyId() {
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.PRODUCTION.ordinal()))
            .thenReturn(Optional.of(knowledgeBase(20L, "Docs")));

        long knowledgeBaseId = KnowledgeBaseResolver.resolveKnowledgeBaseId(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs", KNOWLEDGE_BASE_ID, 10L)), PRODUCTION_ID,
            knowledgeBaseService);

        assertThat(knowledgeBaseId).isEqualTo(20L);

        verify(knowledgeBaseService, never()).getKnowledgeBase(anyLong());
    }

    @Test
    void testMissingNameInEnvironmentFails() {
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.PRODUCTION.ordinal()))
            .thenReturn(Optional.empty());

        Parameters inputParameters = ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs"));

        assertThatThrownBy(
            () -> KnowledgeBaseResolver.resolveKnowledgeBaseId(inputParameters, PRODUCTION_ID, knowledgeBaseService))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Knowledge base 'Docs' does not exist in this environment");
    }

    @Test
    void testNeitherKeyFails() {
        Parameters inputParameters = ParametersFactory.create(Map.of());

        assertThatThrownBy(
            () -> KnowledgeBaseResolver.resolveKnowledgeBaseId(inputParameters, PRODUCTION_ID, knowledgeBaseService))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Knowledge base is required");
    }

    @Test
    void testNullEnvironmentFails() {
        Parameters inputParameters = ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs"));

        assertThatThrownBy(
            () -> KnowledgeBaseResolver.resolveKnowledgeBaseId(inputParameters, null, knowledgeBaseService))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The environment is not known, so the knowledge base cannot be resolved");
    }

    @Test
    void testGetEnvironmentIdPrefersContextOverThreadLocal() {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getEnvironmentId()).thenReturn(PRODUCTION_ID);

        EnvironmentContext.set(Environment.DEVELOPMENT);

        assertThat(KnowledgeBaseResolver.getEnvironmentId(context)).isEqualTo(PRODUCTION_ID);
    }

    @Test
    void testGetEnvironmentIdFallsBackToThreadLocal() {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getEnvironmentId()).thenReturn(null);

        EnvironmentContext.set(Environment.STAGING);

        assertThat(KnowledgeBaseResolver.getEnvironmentId(context)).isEqualTo(Environment.STAGING.ordinal());
    }

    @Test
    void testGetEnvironmentIdWithNothingBound() {
        assertThat(KnowledgeBaseResolver.getEnvironmentId(null)).isNull();
    }

    @Test
    void testWithResolvedKnowledgeBaseIdKeepsOtherParameters() {
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.PRODUCTION.ordinal()))
            .thenReturn(Optional.of(knowledgeBase(20L, "Docs")));

        Parameters resolvedParameters = KnowledgeBaseResolver.withResolvedKnowledgeBaseId(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs", QUERY, "invoices")), PRODUCTION_ID,
            knowledgeBaseService);

        assertThat(resolvedParameters.getRequiredLong(KNOWLEDGE_BASE_ID)).isEqualTo(20L);
        assertThat(resolvedParameters.getString(QUERY)).isEqualTo("invoices");
    }

    @Test
    void testFindKnowledgeBaseIdInDevelopmentReturnsNullWhenUnknown() {
        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.DEVELOPMENT.ordinal()))
            .thenReturn(Optional.empty());

        Long knowledgeBaseId = KnowledgeBaseResolver.findKnowledgeBaseIdInDevelopment(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs")), knowledgeBaseService);

        assertThat(knowledgeBaseId).isNull();
    }

    private static KnowledgeBase knowledgeBase(long id, String name) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setId(id);
        knowledgeBase.setName(name);

        return knowledgeBase;
    }
}

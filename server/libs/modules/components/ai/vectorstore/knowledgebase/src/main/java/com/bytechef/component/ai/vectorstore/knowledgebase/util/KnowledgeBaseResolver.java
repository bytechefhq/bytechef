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

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class KnowledgeBaseResolver {

    private KnowledgeBaseResolver() {
    }

    public static @Nullable Long findKnowledgeBaseIdInDevelopment(
        Parameters inputParameters, KnowledgeBaseService knowledgeBaseService) {

        try {
            return resolveKnowledgeBaseId(
                inputParameters, (long) Environment.DEVELOPMENT.ordinal(), knowledgeBaseService);
        } catch (IllegalArgumentException | NoSuchElementException exception) {
            return null;
        }
    }

    public static @Nullable Long getEnvironmentId(@Nullable Context context) {
        if (context instanceof JobContextAware jobContextAware) {
            Long environmentId = jobContextAware.getEnvironmentId();

            if (environmentId != null) {
                return environmentId;
            }
        }

        Environment environment = EnvironmentContext.fetchCurrentEnvironment();

        if (environment == null) {
            return null;
        }

        return (long) environment.ordinal();
    }

    public static long resolveKnowledgeBaseId(
        Parameters inputParameters, @Nullable Long environmentId, KnowledgeBaseService knowledgeBaseService) {

        String name = getKnowledgeBaseName(inputParameters, knowledgeBaseService);

        if (environmentId == null) {
            throw new IllegalStateException(
                "The environment is not known, so the knowledge base cannot be resolved");
        }

        Optional<KnowledgeBase> knowledgeBaseOptional = knowledgeBaseService.fetchKnowledgeBase(
            name, environmentId.intValue());

        KnowledgeBase knowledgeBase = knowledgeBaseOptional.orElseThrow(
            () -> new IllegalArgumentException(
                "Knowledge base '" + name + "' does not exist in this environment"));

        return knowledgeBase.getId();
    }

    public static Parameters withResolvedKnowledgeBaseId(
        Parameters inputParameters, @Nullable Long environmentId, KnowledgeBaseService knowledgeBaseService) {

        long knowledgeBaseId = resolveKnowledgeBaseId(inputParameters, environmentId, knowledgeBaseService);

        Map<String, Object> resolvedParameters = new HashMap<>(inputParameters);

        resolvedParameters.put(KNOWLEDGE_BASE_ID, knowledgeBaseId);

        return ParametersFactory.create(resolvedParameters);
    }

    private static String getKnowledgeBaseName(Parameters inputParameters, KnowledgeBaseService knowledgeBaseService) {
        String name = inputParameters.getString(KNOWLEDGE_BASE_NAME);

        if (name != null && !name.isBlank()) {
            return name;
        }

        Long legacyKnowledgeBaseId = inputParameters.getLong(KNOWLEDGE_BASE_ID);

        if (legacyKnowledgeBaseId == null) {
            throw new IllegalArgumentException("Knowledge base is required");
        }

        KnowledgeBase legacyKnowledgeBase = knowledgeBaseService.getKnowledgeBase(legacyKnowledgeBaseId);

        return legacyKnowledgeBase.getName();
    }
}

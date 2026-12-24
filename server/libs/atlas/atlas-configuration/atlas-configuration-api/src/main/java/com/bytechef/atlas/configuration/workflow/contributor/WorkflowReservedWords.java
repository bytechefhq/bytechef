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

package com.bytechef.atlas.configuration.workflow.contributor;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import java.util.HashSet;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The field names a workflow definition may use outside of parameters.
 *
 * @author Ivica Cardic
 */
public class WorkflowReservedWords {

    private static final Logger log = LoggerFactory.getLogger(WorkflowReservedWords.class);

    private WorkflowReservedWords() {
    }

    public static boolean contains(String word) {
        return ReservedWordsHolder.RESERVED_WORDS.contains(word);
    }

    private static Set<String> loadReservedWords() {
        Set<String> reservedWords = new HashSet<>(WorkflowConstants.WORKFLOW_DEFINITION_CONSTANTS);

        try {
            ServiceLoader<WorkflowReservedWordContributor> serviceLoader = ServiceLoader.load(
                WorkflowReservedWordContributor.class, WorkflowReservedWordContributor.class.getClassLoader());

            for (WorkflowReservedWordContributor workflowReservedWordContributor : serviceLoader) {
                reservedWords.addAll(workflowReservedWordContributor.getReservedWords());
            }
        } catch (ServiceConfigurationError serviceConfigurationError) {
            if (log.isDebugEnabled()) {
                log.debug(serviceConfigurationError.getMessage(), serviceConfigurationError);
            }
        }

        return Set.copyOf(reservedWords);
    }

    private static class ReservedWordsHolder {

        private static final Set<String> RESERVED_WORDS = loadReservedWords();
    }
}

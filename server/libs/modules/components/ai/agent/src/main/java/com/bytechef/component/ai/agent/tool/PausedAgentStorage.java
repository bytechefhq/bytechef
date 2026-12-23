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

package com.bytechef.component.ai.agent.tool;

import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Data.Scope;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ActionContextAware;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps what a paused agent needs to go on. It is stored in Data Storage and the continue parameters carry only its
 * key, or it travels in the continue parameters when the run has no place in Data Storage.
 *
 * @param <T> the type of the stored value
 * @author Ivica Cardic
 */
public final class PausedAgentStorage<T> {

    private static final Logger log = LoggerFactory.getLogger(PausedAgentStorage.class);

    private final String dataStorageKeyPrefix;
    private final String keyContinueParameterKey;
    private final String valueContinueParameterKey;
    private final Class<T> valueType;

    /**
     * @param valueContinueParameterKey the continue parameter that carries the value itself
     * @param keyContinueParameterKey   the continue parameter that carries the key in Data Storage
     */
    public PausedAgentStorage(
        Class<T> valueType, String valueContinueParameterKey, String keyContinueParameterKey,
        String dataStorageKeyPrefix) {

        this.dataStorageKeyPrefix = dataStorageKeyPrefix;
        this.keyContinueParameterKey = keyContinueParameterKey;
        this.valueContinueParameterKey = valueContinueParameterKey;
        this.valueType = valueType;
    }

    public void put(
        Map<String, Object> continueParameters, T value, ActionContextAware actionContextAware) {

        remove(continueParameters);

        String dataStorageKey = getDataStorageKey(actionContextAware);

        if (dataStorageKey != null && store(actionContextAware, dataStorageKey, value)) {
            continueParameters.put(keyContinueParameterKey, dataStorageKey);
        } else {
            continueParameters.put(valueContinueParameterKey, value);
        }
    }

    public @Nullable T fetch(Parameters continueParameters, ActionContext context) {
        String dataStorageKey = continueParameters.getString(keyContinueParameterKey);

        if (dataStorageKey == null) {
            return continueParameters.get(valueContinueParameterKey, valueType);
        }

        Optional<Object> storedValueOptional =
            context.data(data -> data.fetch(Scope.CURRENT_EXECUTION, dataStorageKey));

        return storedValueOptional
            .map(storedValue -> ConvertUtils.convertValue(storedValue, valueType))
            .orElse(null);
    }

    public boolean isStored(Map<String, ?> continueParameters) {
        return continueParameters.containsKey(valueContinueParameterKey) ||
            continueParameters.containsKey(keyContinueParameterKey);
    }

    public void remove(Map<String, Object> continueParameters) {
        continueParameters.remove(valueContinueParameterKey);
        continueParameters.remove(keyContinueParameterKey);
    }

    private @Nullable String getDataStorageKey(ActionContextAware actionContextAware) {
        Long taskExecutionId = actionContextAware.getTaskExecutionId();

        if (actionContextAware.isEditorEnvironment() || actionContextAware.getJobId() == null ||
            taskExecutionId == null || actionContextAware.getEnvironmentId() == null ||
            actionContextAware.getPlatformType() == null) {

            return null;
        }

        int toolDepth = actionContextAware.getToolDepth();

        // the agent that calls another agent as a tool is paused together with it
        return dataStorageKeyPrefix + taskExecutionId + (toolDepth == 0 ? "" : "_" + toolDepth);
    }

    private boolean store(ActionContextAware actionContextAware, String dataStorageKey, T value) {

        Map<?, ?> valueMap = ConvertUtils.convertValue(value, Map.class);

        return actionContextAware.data(data -> {
            try {
                data.put(Scope.CURRENT_EXECUTION, dataStorageKey, valueMap);

                return true;
            } catch (IllegalArgumentException exception) {
                log.warn(
                    "The state of the paused agent could not be stored in Data Storage, so it is kept in the suspend",
                    exception);

                return false;
            }
        });
    }
}

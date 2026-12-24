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

package com.bytechef.platform.component.service;

import com.bytechef.component.definition.UnifiedApiDefinition.ModelType;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.definition.unified.base.model.UnifiedInputModel;
import com.bytechef.component.definition.unified.base.model.UnifiedOutputModel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.UnifiedApiPage;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public interface UnifiedApiDefinitionService {

    /**
     * Creates a record in the provider the connection belongs to.
     *
     * @return the id of the created record
     */
    String executeCreate(
        UnifiedApiCategory category, ModelType modelType, UnifiedInputModel unifiedInputModel,
        ComponentConnection componentConnection);

    void executeDelete(
        UnifiedApiCategory category, ModelType modelType, String id, ComponentConnection componentConnection);

    UnifiedOutputModel executeGet(
        UnifiedApiCategory category, ModelType modelType, String id, ComponentConnection componentConnection);

    /**
     * @param cursorParameters the {@link UnifiedApiPage#cursorParameters()} of the previous page, or an empty map for
     *                         the first page
     */
    UnifiedApiPage executeGetPage(
        UnifiedApiCategory category, ModelType modelType, Map<String, ?> cursorParameters,
        ComponentConnection componentConnection);

    void executeUpdate(
        UnifiedApiCategory category, ModelType modelType, String id, UnifiedInputModel unifiedInputModel,
        ComponentConnection componentConnection);

    List<ComponentDefinition> getUnifiedApiComponentDefinitions(UnifiedApiCategory category);
}

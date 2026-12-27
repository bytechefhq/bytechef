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

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.definition.UnifiedApiDefinition;
import com.bytechef.component.definition.UnifiedApiDefinition.ModelType;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.definition.unified.base.adapter.ProviderModelAdapter;
import com.bytechef.component.definition.unified.base.mapper.ProviderModelMapper;
import com.bytechef.component.definition.unified.base.model.ProviderInputModel;
import com.bytechef.component.definition.unified.base.model.ProviderOutputModel;
import com.bytechef.component.definition.unified.base.model.UnifiedInputModel;
import com.bytechef.component.definition.unified.base.model.UnifiedOutputModel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.UnifiedApiPage;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service("unifiedApiService")
public class UnifiedApiDefinitionServiceImpl implements UnifiedApiDefinitionService {

    private final ComponentDefinitionRegistry componentDefinitionRegistry;
    private final ContextFactory contextFactory;

    @SuppressFBWarnings("EI")
    public UnifiedApiDefinitionServiceImpl(
        @Lazy ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory) {

        this.componentDefinitionRegistry = componentDefinitionRegistry;
        this.contextFactory = contextFactory;
    }

    @Override
    public String executeCreate(
        UnifiedApiCategory category, ModelType modelType, UnifiedInputModel unifiedInputModel,
        ComponentConnection componentConnection) {

        String componentName = componentConnection.getComponentName();

        ProviderModelAdapter<? super ProviderInputModel, ? extends ProviderOutputModel> providerModelAdapter =
            getProviderModelAdapter(componentName, category, modelType);
        ProviderModelMapper<? super UnifiedInputModel, ? extends UnifiedOutputModel, ? extends ProviderInputModel, ? super ProviderOutputModel> providerModelMapper =
            getProviderModelMapper(componentName, category, modelType);

        return providerModelAdapter.create(
            providerModelMapper.desunify(unifiedInputModel, List.of()),
            ParametersFactory.create(componentConnection.getParameters()),
            contextFactory.createContext(componentName, componentConnection));
    }

    @Override
    public void executeDelete(
        UnifiedApiCategory category, ModelType modelType, String id, ComponentConnection componentConnection) {

        String componentName = componentConnection.getComponentName();

        ProviderModelAdapter<? super ProviderInputModel, ? extends ProviderOutputModel> providerModelAdapter =
            getProviderModelAdapter(componentName, category, modelType);

        providerModelAdapter.delete(
            id, ParametersFactory.create(componentConnection.getParameters()),
            contextFactory.createContext(componentName, componentConnection));
    }

    @Override
    public UnifiedOutputModel executeGet(
        UnifiedApiCategory category, ModelType modelType, String id, ComponentConnection componentConnection) {

        String componentName = componentConnection.getComponentName();

        ProviderModelAdapter<? super ProviderInputModel, ? extends ProviderOutputModel> providerModelAdapter =
            getProviderModelAdapter(componentName, category, modelType);
        ProviderModelMapper<? super UnifiedInputModel, ? extends UnifiedOutputModel, ? extends ProviderInputModel, ? super ProviderOutputModel> providerModelMapper =
            getProviderModelMapper(componentName, category, modelType);

        ProviderOutputModel providerOutputModel = providerModelAdapter.get(
            id, ParametersFactory.create(componentConnection.getParameters()),
            contextFactory.createContext(componentName, componentConnection));

        return providerModelMapper.unify(providerOutputModel, List.of());
    }

    @Override
    public UnifiedApiPage executeGetPage(
        UnifiedApiCategory category, ModelType modelType, Map<String, ?> cursorParameters,
        ComponentConnection componentConnection) {

        String componentName = componentConnection.getComponentName();

        ProviderModelAdapter<? super ProviderInputModel, ? extends ProviderOutputModel> providerModelAdapter =
            getProviderModelAdapter(componentName, category, modelType);
        ProviderModelMapper<? super UnifiedInputModel, ? extends UnifiedOutputModel, ? extends ProviderInputModel, ? super ProviderOutputModel> providerModelMapper =
            getProviderModelMapper(componentName, category, modelType);

        ProviderModelAdapter.Page<? extends ProviderOutputModel> page = providerModelAdapter.getPage(
            ParametersFactory.create(componentConnection.getParameters()), ParametersFactory.create(cursorParameters),
            contextFactory.createContext(componentName, componentConnection));

        List<UnifiedOutputModel> content = new ArrayList<>();

        for (ProviderOutputModel providerOutputModel : page.content()) {
            content.add(providerModelMapper.unify(providerOutputModel, List.of()));
        }

        return new UnifiedApiPage(content, page.cursorParameters());
    }

    @Override
    public void executeUpdate(
        UnifiedApiCategory category, ModelType modelType, String id, UnifiedInputModel unifiedInputModel,
        ComponentConnection componentConnection) {

        String componentName = componentConnection.getComponentName();

        ProviderModelAdapter<? super ProviderInputModel, ? extends ProviderOutputModel> providerModelAdapter =
            getProviderModelAdapter(componentName, category, modelType);
        ProviderModelMapper<? super UnifiedInputModel, ? extends UnifiedOutputModel, ? extends ProviderInputModel, ? super ProviderOutputModel> providerModelMapper =
            getProviderModelMapper(componentName, category, modelType);

        providerModelAdapter.update(
            id, providerModelMapper.desunify(unifiedInputModel, List.of()),
            ParametersFactory.create(componentConnection.getParameters()),
            contextFactory.createContext(componentName, componentConnection));
    }

    @Override
    public List<ComponentDefinition> getUnifiedApiComponentDefinitions(UnifiedApiCategory category) {
        return componentDefinitionRegistry.getComponentDefinitions()
            .stream()
            .filter(componentDefinition -> componentDefinition.getUnifiedApi()
                .map(UnifiedApiDefinition::getCategory)
                .filter(unifiedApiCategory -> unifiedApiCategory == category)
                .isPresent())
            .map(ComponentDefinition::new)
            .toList();
    }

    @SuppressWarnings("unchecked")
    private
        ProviderModelMapper<? super UnifiedInputModel, ? extends UnifiedOutputModel, ? extends ProviderInputModel, ? super ProviderOutputModel>
        getProviderModelMapper(
            String componentName, UnifiedApiDefinition.UnifiedApiCategory category, ModelType modelType) {

        return (ProviderModelMapper<? super UnifiedInputModel, ? extends UnifiedOutputModel, ? extends ProviderInputModel, ? super ProviderOutputModel>) componentDefinitionRegistry
            .getComponentDefinitions()
            .stream()
            .filter(componentDefinition -> OptionalUtils.isPresent(componentDefinition.getUnifiedApi()) &&
                componentName.equals(componentDefinition.getName()))
            .map(com.bytechef.component.definition.ComponentDefinition::getUnifiedApi)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "Unified API provider model mapper for component: %s not found".formatted(componentName)))
            .filter(unifiedApiDefinition -> unifiedApiDefinition.getCategory() == category)
            .map(UnifiedApiDefinition::getProviderMappers)
            .orElseThrow(() -> new IllegalArgumentException(
                "Unified API provider model mapper for category: %s not found".formatted(category)))
            .stream()
            .filter(providerModelMapper -> providerModelMapper.getModelType() == modelType)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "Unified API provider model mapper for model type: %s not found".formatted(modelType)));
    }

    @SuppressWarnings("unchecked")
    private ProviderModelAdapter<? super ProviderInputModel, ? extends ProviderOutputModel>
        getProviderModelAdapter(
            String componentName, UnifiedApiCategory category, ModelType modelType) {

        return (ProviderModelAdapter<? super ProviderInputModel, ? extends ProviderOutputModel>) componentDefinitionRegistry
            .getComponentDefinitions()
            .stream()
            .filter(componentDefinition -> OptionalUtils.isPresent(componentDefinition.getUnifiedApi()) &&
                componentName.equals(componentDefinition.getName()))
            .map(com.bytechef.component.definition.ComponentDefinition::getUnifiedApi)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "Unified API provider model adapter for component: %s not found".formatted(componentName)))
            .filter(unifiedApiDefinition -> unifiedApiDefinition.getCategory() == category)
            .map(UnifiedApiDefinition::getProviderAdapters)
            .orElseThrow(() -> new IllegalArgumentException(
                "Unified API provider model adapter for category: %s not found".formatted(category)))
            .stream()
            .filter(providerModelAdapter -> providerModelAdapter.getModelType() == modelType)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "Unified API provider model adapter for model type: %s not found".formatted(modelType)));
    }
}

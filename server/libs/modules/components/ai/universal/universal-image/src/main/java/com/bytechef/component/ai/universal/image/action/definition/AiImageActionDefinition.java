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

package com.bytechef.component.ai.universal.image.action.definition;

import static com.bytechef.component.ai.llm.constant.LLMConstants.PROVIDER;
import static com.bytechef.component.definition.Authorization.TOKEN;

import com.bytechef.component.ai.llm.ImageModel;
import com.bytechef.component.ai.llm.azure.openai.action.AzureOpenAiCreateImageAction;
import com.bytechef.component.ai.llm.openai.action.OpenAiCreateImageAction;
import com.bytechef.component.ai.llm.stability.action.StabilityCreateImageAction;
import com.bytechef.component.ai.universal.image.action.AiImageAction;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.component.definition.AbstractActionDefinitionWrapper;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Marko Kriskovic
 */
public class AiImageActionDefinition extends AbstractActionDefinitionWrapper {

    private final AiImageAction aiImageAction;
    private final ApplicationProperties.Ai.Provider aiProvider;
    private final PropertyService propertyService;

    @SuppressFBWarnings("EI")
    public AiImageActionDefinition(
        ActionDefinition actionDefinition, ApplicationProperties.Ai.Provider aiProvider,
        AiImageAction aiImageAction, PropertyService propertyService) {

        super(actionDefinition);

        this.aiImageAction = aiImageAction;
        this.aiProvider = aiProvider;
        this.propertyService = propertyService;
    }

    @Override
    public Optional<BasePerformFunction> getPerform() {
        return Optional.of((PerformFunction) this::perform);
    }

    protected Object perform(
        Parameters inputParameters, Parameters connectionParameter, ActionContext context) {

        Map<String, String> modelConnectionParametersMap = new HashMap<>();

        ActionContextAware actionContextAware = (ActionContextAware) context;

        Long environmentId = actionContextAware.getEnvironmentId();

        List<String> activeProviderKeys = propertyService.getProperties(
            Arrays.stream(Provider.values())
                .map(Provider::getKey)
                .toList(),
            Scope.PLATFORM, null, environmentId)
            .stream()
            .filter(property -> property.getValue() != null && property.isEnabled())
            .map(Property::getKey)
            .toList();

        Parameters modelInputParameters = aiImageAction.createParameters(inputParameters);
        Parameters modelConnectionParameters = ParametersFactory.create(modelConnectionParametersMap);

        ImageModel imageModel = getImageModel(
            inputParameters, activeProviderKeys, modelConnectionParametersMap, environmentId);

        Provider provider = Provider.valueOf(inputParameters.getRequiredString(PROVIDER));

        return AiUsageContextHolder.callWithProvider(
            provider.getName(), () -> imageModel.getResponse(modelInputParameters, modelConnectionParameters));
    }

    private String getAiProviderToken(String key, List<String> activeProviderKeys, Long environmentId) {
        return activeProviderKeys.stream()
            .filter(key::equals)
            .findFirst()
            .map(curKey -> propertyService.getProperty(curKey, Scope.PLATFORM, null, environmentId))
            .map(property -> (String) property.get("apiKey"))
            .orElse(null);
    }

    ImageModel getImageModel(
        Parameters inputParameters, List<String> activeProviderKeys,
        Map<String, String> modelConnectionParametersMap, Long environmentId) {

        Provider provider = Provider.valueOf(inputParameters.getRequiredString(PROVIDER));

        ImageModel imageModel = switch (provider) {
            case AZURE_OPEN_AI -> AzureOpenAiCreateImageAction.IMAGE_MODEL;
            case OPEN_AI -> OpenAiCreateImageAction.IMAGE_MODEL;
            case STABILITY -> StabilityCreateImageAction.IMAGE_MODEL;
            default -> throw new IllegalArgumentException("Invalid provider");
        };

        modelConnectionParametersMap.put(TOKEN, getToken(provider, activeProviderKeys, environmentId));

        return imageModel;
    }

    private String getToken(Provider provider, List<String> activeProviderKeys, Long environmentId) {
        String token = getAiProviderToken(provider.getKey(), activeProviderKeys, environmentId);

        if (token == null) {
            token = aiProvider.getApiKey(provider.getName());
        }

        return token;
    }
}

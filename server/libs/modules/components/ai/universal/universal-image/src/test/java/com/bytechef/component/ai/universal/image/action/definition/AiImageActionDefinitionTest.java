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

import static com.bytechef.component.ai.llm.constant.LLMConstants.MODEL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.PROVIDER;
import static com.bytechef.component.definition.Authorization.TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.ai.llm.ImageModel;
import com.bytechef.component.ai.llm.azure.openai.action.AzureOpenAiCreateImageAction;
import com.bytechef.component.ai.llm.openai.action.OpenAiCreateImageAction;
import com.bytechef.component.ai.llm.stability.action.StabilityCreateImageAction;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @author Ivica Cardic
 */
class AiImageActionDefinitionTest {

    private static final long ENVIRONMENT_ID = 1L;

    @ParameterizedTest
    @MethodSource("provideImageModels")
    void testGetImageModelUsesTheApplicationPropertiesApiKey(Provider provider, ImageModel imageModel) {
        AiImageActionDefinition aiImageActionDefinition = createAiImageActionDefinition(
            createAiProvider(), mock(PropertyService.class));

        Map<String, String> modelConnectionParametersMap = new HashMap<>();

        ImageModel resolvedImageModel = aiImageActionDefinition.getImageModel(
            createInputParameters(provider), List.of(), modelConnectionParametersMap, ENVIRONMENT_ID);

        assertThat(resolvedImageModel).isSameAs(imageModel);
        assertThat(modelConnectionParametersMap).containsEntry(TOKEN, provider.getName() + "-api-key");
    }

    @Test
    void testGetImageModelPrefersTheApiKeySavedInSettings() {
        PropertyService propertyService = mock(PropertyService.class);

        Property property = new Property();

        property.setValue(Map.of("apiKey", "settings-api-key"));

        when(propertyService.getProperty(Provider.STABILITY.getKey(), Scope.PLATFORM, null, ENVIRONMENT_ID))
            .thenReturn(property);

        AiImageActionDefinition aiImageActionDefinition = createAiImageActionDefinition(
            createAiProvider(), propertyService);

        Map<String, String> modelConnectionParametersMap = new HashMap<>();

        ImageModel imageModel = aiImageActionDefinition.getImageModel(
            createInputParameters(Provider.STABILITY), List.of(Provider.STABILITY.getKey()),
            modelConnectionParametersMap, ENVIRONMENT_ID);

        assertThat(imageModel).isSameAs(StabilityCreateImageAction.IMAGE_MODEL);
        assertThat(modelConnectionParametersMap).containsEntry(TOKEN, "settings-api-key");
    }

    @Test
    void testGetImageModelResolvesABlankApplicationPropertiesApiKeyAsNull() {
        ApplicationProperties.Ai.Provider aiProvider = createAiProvider();

        ApplicationProperties.Ai.Provider.OpenAi openAi = aiProvider.getOpenAi();

        openAi.setApiKey(" ");

        AiImageActionDefinition aiImageActionDefinition = createAiImageActionDefinition(
            aiProvider, mock(PropertyService.class));

        Map<String, String> modelConnectionParametersMap = new HashMap<>();

        ImageModel imageModel = aiImageActionDefinition.getImageModel(
            createInputParameters(Provider.OPEN_AI), List.of(), modelConnectionParametersMap, ENVIRONMENT_ID);

        assertThat(imageModel).isSameAs(OpenAiCreateImageAction.IMAGE_MODEL);
        assertThat(modelConnectionParametersMap).containsEntry(TOKEN, null);
    }

    @Test
    void testGetImageModelRejectsAProviderWithoutAnImageModel() {
        AiImageActionDefinition aiImageActionDefinition = createAiImageActionDefinition(
            createAiProvider(), mock(PropertyService.class));

        Parameters inputParameters = createInputParameters(Provider.ANTHROPIC);
        Map<String, String> modelConnectionParametersMap = new HashMap<>();

        assertThrows(
            IllegalArgumentException.class,
            () -> aiImageActionDefinition.getImageModel(
                inputParameters, List.of(), modelConnectionParametersMap, ENVIRONMENT_ID));
    }

    private static Stream<Arguments> provideImageModels() {
        return Stream.of(
            Arguments.of(Provider.AZURE_OPEN_AI, AzureOpenAiCreateImageAction.IMAGE_MODEL),
            Arguments.of(Provider.OPEN_AI, OpenAiCreateImageAction.IMAGE_MODEL),
            Arguments.of(Provider.STABILITY, StabilityCreateImageAction.IMAGE_MODEL));
    }

    private static ApplicationProperties.Ai.Provider createAiProvider() {
        ApplicationProperties.Ai.Provider aiProvider = new ApplicationProperties.Ai.Provider();

        ApplicationProperties.Ai.Provider.AzureOpenAi azureOpenAi = aiProvider.getAzureOpenAi();

        azureOpenAi.setApiKey("azureOpenAi-api-key");

        ApplicationProperties.Ai.Provider.OpenAi openAi = aiProvider.getOpenAi();

        openAi.setApiKey("openAi-api-key");

        ApplicationProperties.Ai.Provider.Stability stability = aiProvider.getStability();

        stability.setApiKey("stability-api-key");

        return aiProvider;
    }

    private static AiImageActionDefinition createAiImageActionDefinition(
        ApplicationProperties.Ai.Provider aiProvider, PropertyService propertyService) {

        return new AiImageActionDefinition(
            mock(ActionDefinition.class), aiProvider, inputParameters -> inputParameters, propertyService);
    }

    private static Parameters createInputParameters(Provider provider) {
        return MockParametersFactory.create(Map.of(MODEL, "model", PROVIDER, provider.name()));
    }
}

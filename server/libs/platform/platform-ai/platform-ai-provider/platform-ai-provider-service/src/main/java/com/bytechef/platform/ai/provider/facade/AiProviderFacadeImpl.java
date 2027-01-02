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

package com.bytechef.platform.ai.provider.facade;

import com.bytechef.component.ai.llm.util.AnthropicThinkingUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.model.catalog.CatalogModel;
import com.bytechef.platform.ai.model.catalog.CatalogProviderIds;
import com.bytechef.platform.ai.model.catalog.ModelCatalog;
import com.bytechef.platform.ai.provider.audit.AiProviderAuditEvents;
import com.bytechef.platform.ai.provider.audit.AiProviderAuditMapper;
import com.bytechef.platform.ai.provider.dto.AiDefaultModelDTO;
import com.bytechef.platform.ai.provider.dto.AiDefaultModelWithApiKeyDTO;
import com.bytechef.platform.ai.provider.dto.AiProviderCatalogItemDTO;
import com.bytechef.platform.ai.provider.dto.AiProviderDTO;
import com.bytechef.platform.ai.provider.ollama.OllamaModelClient;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.connection.aiprovider.AiProviderConnectionSource;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class AiProviderFacadeImpl implements AiProviderFacade {

    private static final Logger log = LoggerFactory.getLogger(AiProviderFacadeImpl.class);

    private final AiProviderConnectionSource aiProviderConnectionSource;
    private final ComponentDefinitionService componentDefinitionService;
    private final ObjectProvider<ModelCatalog> modelCatalogProvider;
    private final OllamaModelClient ollamaModelClient;
    private final PropertyService propertyService;
    private final ApplicationProperties applicationProperties;

    @SuppressFBWarnings("EI")
    public AiProviderFacadeImpl(
        AiProviderConnectionSource aiProviderConnectionSource,
        ComponentDefinitionService componentDefinitionService, ObjectProvider<ModelCatalog> modelCatalogProvider,
        OllamaModelClient ollamaModelClient,
        PropertyService propertyService, ApplicationProperties applicationProperties) {

        this.aiProviderConnectionSource = aiProviderConnectionSource;
        this.componentDefinitionService = componentDefinitionService;
        this.modelCatalogProvider = modelCatalogProvider;
        this.ollamaModelClient = ollamaModelClient;
        this.propertyService = propertyService;
        this.applicationProperties = applicationProperties;
    }

    @Override
    @Audited(event = AiProviderAuditEvents.AI_PROVIDER_DELETED, data = {
        @AuditData(key = "aiProviderId", value = "#id"),
        @AuditData(key = "environment", value = "#environment")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void deleteAiProvider(int id, int environment) {
        Provider provider = getProvider(id);

        if (fetchSavedProperty(provider, environment).isEmpty()) {
            throw new IllegalArgumentException("Property not found: " + provider.getKey());
        }

        propertyService.delete(provider.getKey(), Scope.PLATFORM, null, (long) environment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiProviderCatalogItemDTO> getAiChatProviderCatalog(int environment) {
        List<ComponentDefinition> componentDefinitions = componentDefinitionService.getComponentDefinitions();

        List<Property> properties = propertyService.getProperties(
            Provider.CHAT_PROVIDERS.stream()
                .map(Provider::getKey)
                .toList(),
            Scope.PLATFORM, null, (long) environment);

        return Provider.CHAT_PROVIDERS.stream()
            .map(provider -> {
                String providerName = provider.getName()
                    .toLowerCase();

                ComponentDefinition componentDefinition = componentDefinitions.stream()
                    .filter(curComponentDefinition -> providerName.contains(
                        curComponentDefinition.getName()
                            .toLowerCase()))
                    .max(Comparator.comparingInt(curComponentDefinition -> curComponentDefinition.getName()
                        .length()))
                    .orElse(null);

                if (componentDefinition == null) {
                    return null;
                }

                Property property = properties.stream()
                    .filter(curProperty -> curProperty.getKey()
                        .equals(provider.getKey()))
                    .findFirst()
                    .orElse(null);

                boolean enabled = aiProviderConnectionSource.getSupportedProviders()
                    .contains(provider)
                        ? aiProviderConnectionSource.isEnabled(provider, environment)
                        : (property != null ? property.isEnabled() : isConfiguredInApplicationProperties(provider));

                ComponentDefinition fullComponentDefinition = resolveFullComponentDefinition(componentDefinition);

                List<AiProviderCatalogItemDTO.Model> models = enabled && provider == Provider.OLLAMA
                    ? readOllamaChatModels(fullComponentDefinition, environment)
                    : labelModels(
                        modelCatalogProvider.getIfAvailable(), provider, readChatModels(fullComponentDefinition));

                return new AiProviderCatalogItemDTO(
                    provider.getKey(), componentDefinition.getName(), provider.getLabel(),
                    componentDefinition.getIcon(),
                    enabled && fullComponentDefinition != null, models.isEmpty(), models,
                    ReasoningEffort.levels(provider));
            })
            .filter(Objects::nonNull)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AiDefaultModelDTO getAiDefaultChatModel(int environmentId) {
        return getAiDefaultChatModel(null, environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public AiDefaultModelDTO getAiDefaultChatModel(String providerKey, int environmentId) {
        Provider preferredProvider = Provider.fetchByNameOrKey(providerKey);

        return getAiProviders(environmentId)
            .stream()
            .filter(AiProviderDTO::enabled)
            .map(aiProviderDTO -> getProvider(aiProviderDTO.id()))
            .filter(Provider.CHAT_PROVIDERS::contains)
            .filter(provider -> providerKey == null || provider == preferredProvider)
            .map(provider -> {
                String model = resolveDefaultChatModel(provider, environmentId);

                if (model == null || model.isBlank()) {
                    return null;
                }

                return new AiDefaultModelDTO(provider.getKey(), model);
            })
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public AiDefaultModelWithApiKeyDTO getAiDefaultChatModelApiKey(int environmentId) {
        return resolveWithApiKey(getAiDefaultChatModel(environmentId), environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public AiDefaultModelDTO getAiDefaultEmbeddingModel(int environmentId) {
        return getAiProviders(environmentId)
            .stream()
            .filter(AiProviderDTO::enabled)
            .filter(AiProviderDTO::supportsEmbeddings)
            .map(aiProviderDTO -> {
                Provider provider = getProvider(aiProviderDTO.id());

                String model = resolveDefaultEmbeddingModel(provider, environmentId);

                if (model == null || model.isBlank()) {
                    return null;
                }

                return new AiDefaultModelDTO(provider.getKey(), model);
            })
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public AiDefaultModelWithApiKeyDTO getAiDefaultEmbeddingModelApiKey(int environmentId) {
        return resolveWithApiKey(getAiDefaultEmbeddingModel(environmentId), environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public String getApiKey(String provider, int environment) {
        return resolveApiKey(Provider.valueOfKey(provider), environment);
    }

    @Override
    @Transactional(readOnly = true)
    public String getUrl(String provider, int environment) {
        return resolveUrl(Provider.valueOfKey(provider), environment);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    @Transactional(readOnly = true)
    public List<AiProviderDTO> getAiProviders(int environment) {
        List<ComponentDefinition> componentDefinitions = componentDefinitionService.getComponentDefinitions();

        List<Property> properties = propertyService.getProperties(
            Arrays.stream(Provider.values())
                .map(Provider::getKey)
                .toList(),
            Scope.PLATFORM, null, (long) environment);

        return Arrays.stream(Provider.values())
            .map(provider -> {
                ComponentDefinition componentDefinition = componentDefinitions.stream()
                    .filter(curComponentDefinition -> {
                        String name = provider.getName();

                        return name.contains(curComponentDefinition.getName());
                    })
                    .findFirst()
                    .orElse(null);
//                    .orElseThrow(
//                        () -> new IllegalStateException(
//                            "Component definition not found for provider: " + provider.getKey()));

                if (componentDefinition == null) {
                    return null;
                }

                Property property = properties.stream()
                    .filter(curProperty -> Objects.equals(curProperty.getKey(), provider.getKey()))
                    .findFirst()
                    .orElse(null);

                String apiKey = property != null ? (String) property.get("apiKey") : null;

                if (apiKey == null || apiKey.isBlank()) {
                    apiKey = getConfigApiKey(provider);
                }

                String url = property != null ? (String) property.get("url") : null;

                if (url == null || url.isBlank()) {
                    url = getConfigUrl(provider);
                }

                boolean enabled =
                    property != null ? property.isEnabled() : isConfiguredInApplicationProperties(provider);

                return new AiProviderDTO(
                    provider.getId(), provider.getLabel(), componentDefinition.getIcon(), apiKey, url, enabled,
                    provider.requiresApiKey(), provider.requiresEndpoint(), provider.isChatSupported(),
                    provider.isImageSupported(), provider.isEmbeddingSupported(), isCopilotDocsProvider(provider));
            })
            .filter(Objects::nonNull)
            .toList();
    }

    @Override
    @Audited(event = AiProviderAuditEvents.AI_PROVIDER_UPDATED, data = {
        @AuditData(key = "aiProviderId", value = "#id"),
        @AuditData(key = "enabled", value = "#enabled"),
        @AuditData(key = "environment", value = "#environment")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void updateAiProvider(int id, boolean enabled, int environment) {
        Provider provider = getProvider(id);

        propertyService.update(provider.getKey(), enabled, Scope.PLATFORM, null, (long) environment);
    }

    @Override
    @Audited(event = AiProviderAuditEvents.AI_PROVIDER_UPDATED, mapper = AiProviderAuditMapper.class, data = {
        @AuditData(key = "aiProviderId", value = "#id"),
        @AuditData(key = "environment", value = "#environment")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void updateAiProvider(int id, String apiKey, String url, int environment) {
        Provider provider = getProvider(id);

        Optional<Property> propertyOptional = fetchPropertyToUpdate(provider, apiKey, environment);

        Map<String, Object> values = propertyOptional
            .map(property -> new HashMap<String, Object>(property.getValue()))
            .orElseGet(HashMap::new);

        if (apiKey != null) {
            if (apiKey.isBlank()) {
                values.remove("apiKey");
            } else {
                values.put("apiKey", apiKey);
            }
        }

        if (url == null || url.isBlank()) {
            values.remove("url");
        } else {
            values.put("url", url);
        }

        if (values.isEmpty()) {
            clearAiProvider(provider, propertyOptional.orElse(null), environment);

            return;
        }

        propertyService.save(provider.getKey(), values, Scope.PLATFORM, null, (long) environment);
    }

    @Override
    public @Nullable ReasoningEffort getChatReasoningEffort(String providerKey) {
        Provider provider = Provider.fetchByNameOrKey(providerKey);

        if (provider == null) {
            return null;
        }

        return resolveConfiguredReasoningEffort(provider);
    }

    @Override
    public @Nullable Double getChatTemperature(String providerKey) {
        Provider provider = Provider.fetchByNameOrKey(providerKey);

        if (provider == null) {
            return null;
        }

        ApplicationProperties.Ai.Provider.Chat chat = getChatProperties();

        return chat.getTemperature(provider.getName());
    }

    @Override
    public boolean supportsReasoningEffort(String providerKey, String model, int environment) {
        Provider provider = Provider.fetchByNameOrKey(providerKey);

        if (provider == null) {
            return false;
        }

        if (provider == Provider.OLLAMA) {
            List<String> thinkingModels = ollamaModelClient.getThinkingModels(
                resolveUrl(provider, environment), resolveApiKey(provider, environment));

            return thinkingModels.contains(model);
        }

        return isReasoningModel(modelCatalogProvider.getIfAvailable(), provider, model);
    }

    @Override
    public boolean supportsReasoningEffortOff(String providerKey, String model, int environment) {
        Provider provider = Provider.fetchByNameOrKey(providerKey);

        if (provider == null) {
            return false;
        }

        if (provider == Provider.OLLAMA) {
            List<String> thinkingModels = ollamaModelClient.getThinkingModels(
                resolveUrl(provider, environment), resolveApiKey(provider, environment));

            return thinkingModels.contains(model);
        }

        return canTurnReasoningOff(provider, isReasoningModel(modelCatalogProvider.getIfAvailable(), provider, model),
            model);
    }

    private Optional<Property> fetchPropertyToUpdate(Provider provider, @Nullable String apiKey, int environment) {
        try {
            return propertyService.fetchProperty(provider.getKey(), Scope.PLATFORM, null, (long) environment);
        } catch (CredentialNotFoundException credentialNotFoundException) {
            if (apiKey == null && provider.requiresApiKey()) {
                throw credentialNotFoundException;
            }

            log.warn("The saved settings of AI provider {} are missing and get replaced", provider.getKey());

            return fetchSavedProperty(provider, environment);
        }
    }

    private Optional<Property> fetchSavedProperty(Provider provider, int environment) {
        List<Property> properties = propertyService.getProperties(
            List.of(provider.getKey()), Scope.PLATFORM, null, (long) environment);

        return properties.stream()
            .findFirst();
    }

    private void clearAiProvider(Provider provider, @Nullable Property property, int environment) {
        if (property == null) {
            return;
        }

        propertyService.delete(provider.getKey(), Scope.PLATFORM, null, (long) environment);

        if (!property.isEnabled()) {
            propertyService.update(provider.getKey(), false, Scope.PLATFORM, null, (long) environment);
        }
    }

    private static List<AiProviderCatalogItemDTO.Model> extractModelOptions(ActionDefinition actionDefinition) {
        return actionDefinition.getProperties()
            .stream()
            .filter(property -> "model".equals(property.getName()) && property instanceof StringProperty)
            .map(property -> (StringProperty) property)
            .findFirst()
            .map(stringProperty -> stringProperty.getOptions()
                .stream()
                .map(option -> new AiProviderCatalogItemDTO.Model(
                    String.valueOf(option.getValue()), option.getLabel()))
                .toList())
            .orElse(List.of());
    }

    private static Provider getProvider(int id) {
        return Arrays.stream(Provider.values())
            .filter(curProvider -> curProvider.getId() == id)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Provider not found for id: " + id));
    }

    private boolean isCopilotDocsProvider(Provider provider) {
        ApplicationProperties.Ai.Copilot.Embedding.Provider docsProvider = applicationProperties.getAi()
            .getCopilot()
            .getEmbedding()
            .getProvider();

        if (docsProvider == null || !provider.isEmbeddingSupported()) {
            return false;
        }

        return provider.name()
            .replace("_", "")
            .equalsIgnoreCase(docsProvider.name());
    }

    private @Nullable ComponentDefinition resolveFullComponentDefinition(ComponentDefinition componentDefinition) {
        try {
            return componentDefinitionService.getComponentDefinition(
                componentDefinition.getName(), componentDefinition.getVersion());
        } catch (RuntimeException exception) {
            log.warn(
                "Failed to load the full component definition for '{}' v{}; serving the provider as not enabled",
                componentDefinition.getName(), componentDefinition.getVersion(), exception);

            return null;
        }
    }

    private static List<AiProviderCatalogItemDTO.Model> readChatModels(
        @Nullable ComponentDefinition componentDefinition) {

        if (componentDefinition == null) {
            return List.of();
        }

        return componentDefinition.getActions()
            .stream()
            .filter(actionDefinition -> "ask".equals(actionDefinition.getName()))
            .findFirst()
            .map(AiProviderFacadeImpl::extractModelOptions)
            .orElse(List.of());
    }

    private static List<AiProviderCatalogItemDTO.Model> labelModels(
        @Nullable ModelCatalog modelCatalog, Provider provider, List<AiProviderCatalogItemDTO.Model> models) {

        String modelsDevProviderId = CatalogProviderIds.fetchProviderId(provider.getName());

        return models.stream()
            .map(model -> {
                boolean reasoningModel = isReasoningModel(modelCatalog, provider, model.name());

                return new AiProviderCatalogItemDTO.Model(
                    model.name(), resolveLabel(modelCatalog, modelsDevProviderId, model), reasoningModel,
                    canTurnReasoningOff(provider, reasoningModel, model.name()));
            })
            .toList();
    }

    private static String resolveLabel(
        @Nullable ModelCatalog modelCatalog, @Nullable String modelsDevProviderId,
        AiProviderCatalogItemDTO.Model model) {

        if (modelCatalog != null && modelsDevProviderId != null) {
            String displayName = modelCatalog.fetchModel(modelsDevProviderId, model.name())
                .map(CatalogModel::name)
                .orElse(null);

            if (displayName != null && !displayName.isBlank()) {
                return displayName;
            }
        }

        String label = model.label();

        return label != null && !label.isBlank() ? label : model.name();
    }

    private List<AiProviderCatalogItemDTO.Model> readOllamaChatModels(
        ComponentDefinition componentDefinition, int environment) {

        String url = resolveUrl(Provider.OLLAMA, environment);
        String apiKey = resolveApiKey(Provider.OLLAMA, environment);

        List<String> installedModels = ollamaModelClient.getChatModels(url, apiKey);

        if (installedModels.isEmpty()) {
            return labelModels(
                modelCatalogProvider.getIfAvailable(), Provider.OLLAMA, readChatModels(componentDefinition));
        }

        List<String> thinkingModels = ollamaModelClient.getThinkingModels(url, apiKey);

        return installedModels.stream()
            .map(installedModel -> {
                boolean thinkingModel = thinkingModels.contains(installedModel);

                return new AiProviderCatalogItemDTO.Model(installedModel, installedModel, thinkingModel, thinkingModel);
            })
            .toList();
    }

    private String resolveDefaultChatModel(Provider provider, int environment) {
        String model = resolveConfiguredChatModel(provider);

        if ((model == null || model.isBlank()) && provider == Provider.OLLAMA) {
            return getFirst(
                ollamaModelClient.getChatModels(resolveUrl(provider, environment),
                    resolveApiKey(provider, environment)));
        }

        return model;
    }

    private String resolveDefaultEmbeddingModel(Provider provider, int environment) {
        String model = resolveConfiguredEmbeddingModel(provider);

        if ((model == null || model.isBlank()) && provider == Provider.OLLAMA) {
            return getFirst(
                ollamaModelClient.getEmbeddingModels(
                    resolveUrl(provider, environment), resolveApiKey(provider, environment)));
        }

        return model;
    }

    private static @Nullable String getFirst(List<String> models) {
        return models.isEmpty() ? null : models.getFirst();
    }

    private String resolveConfiguredChatModel(Provider provider) {
        ApplicationProperties.Ai.Provider.Chat chat = applicationProperties.getAi()
            .getProvider()
            .getChat();

        return chat.getModel(provider.getName());
    }

    private @Nullable ReasoningEffort resolveConfiguredReasoningEffort(Provider provider) {
        List<ReasoningEffort> levels = ReasoningEffort.levels(provider);

        if (levels.isEmpty()) {
            return null;
        }

        ApplicationProperties.Ai.Provider.Chat chat = getChatProperties();

        ReasoningEffort reasoningEffort = ReasoningEffort.parse(chat.getReasoningEffort(provider.getName()));

        return reasoningEffort == null ? null : reasoningEffort.clamp(provider);
    }

    private ApplicationProperties.Ai.Provider.Chat getChatProperties() {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Provider aiProvider = ai.getProvider();

        return aiProvider.getChat();
    }

    private static boolean canTurnReasoningOff(Provider provider, boolean reasoningModel, String model) {
        return reasoningModel && provider == Provider.ANTHROPIC && AnthropicThinkingUtils.canDisableThinking(model);
    }

    private static boolean isReasoningModel(
        @Nullable ModelCatalog modelCatalog, Provider provider, String model) {

        List<ReasoningEffort> levels = ReasoningEffort.levels(provider);

        if (levels.isEmpty() || provider == Provider.OLLAMA) {
            return false;
        }

        String modelsDevProviderId = CatalogProviderIds.fetchProviderId(provider.getName());

        if (modelCatalog == null || modelsDevProviderId == null) {
            return true;
        }

        return modelCatalog.fetchModel(modelsDevProviderId, model)
            .map(CatalogModel::reasoning)
            .orElse(true);
    }

    private String resolveConfiguredEmbeddingModel(Provider provider) {
        ApplicationProperties.Ai.Provider.Embedding embedding = applicationProperties.getAi()
            .getProvider()
            .getEmbedding();

        return embedding.getModel(provider.getName());
    }

    private String resolveApiKey(Provider provider, int environment) {
        return propertyService.fetchProperty(provider.getKey(), Scope.PLATFORM, null, (long) environment)
            .filter(Property::isEnabled)
            .map(property -> property.get("apiKey"))
            .map(Object::toString)
            .filter(apiKey -> !apiKey.isBlank())
            .orElseGet(() -> getConfigApiKey(provider));
    }

    private String resolveUrl(Provider provider, int environment) {
        return propertyService.fetchProperty(provider.getKey(), Scope.PLATFORM, null, (long) environment)
            .filter(Property::isEnabled)
            .map(property -> property.get("url"))
            .map(Object::toString)
            .filter(url -> !url.isBlank())
            .orElseGet(() -> getConfigUrl(provider));
    }

    private AiDefaultModelWithApiKeyDTO resolveWithApiKey(AiDefaultModelDTO defaultModel, int environment) {
        if (defaultModel == null) {
            return null;
        }

        Provider provider = Provider.valueOfKey(defaultModel.provider());

        String apiKey = resolveApiKey(provider, environment);

        if ((apiKey == null || apiKey.isBlank()) && provider.requiresApiKey()) {
            return null;
        }

        String url = resolveUrl(provider, environment);

        return new AiDefaultModelWithApiKeyDTO(provider, defaultModel.model(), apiKey, url);
    }

    private String getConfigApiKey(Provider provider) {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Provider aiProvider = ai.getProvider();

        return aiProvider.getApiKey(provider.getName());
    }

    private String getConfigUrl(Provider provider) {
        ApplicationProperties.Ai.Provider aiProvider = applicationProperties.getAi()
            .getProvider();

        return switch (provider) {
            case OLLAMA -> aiProvider.getOllama()
                .getUrl();
            default -> null;
        };
    }

    private boolean isConfiguredInApplicationProperties(Provider provider) {
        String apiKey = getConfigApiKey(provider);

        if (apiKey != null && !apiKey.isBlank()) {
            return true;
        }

        if (provider.requiresApiKey()) {
            return false;
        }

        String url = getConfigUrl(provider);

        return url != null && !url.isBlank();
    }
}

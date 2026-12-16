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

package com.bytechef.ee.platform.apiconnector.handler.reader;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableAuthorization;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.ConnectionDefinition;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TriggerDefinition;
import com.bytechef.definition.BaseProperty;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.handler.reader.OpenApiConnection.OAuth2Flow;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.platform.component.definition.ActionDefinitionWrapper;
import com.bytechef.platform.component.definition.ComponentDefinitionWrapper;
import com.bytechef.platform.component.util.OpenApiClientUtils;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.Nulls;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.module.SimpleModule;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ComponentDefinitionReader {

    private static final String CLASSPATH_ICON_PREFIX = "path:";
    private static final Function<ActionDefinition, ActionDefinition.PerformFunction> PERFORM_FUNCTION_FUNCTION =
        actionDefinition -> (inputParameters, connectionParameters, context) -> OpenApiClientUtils.execute(
            inputParameters, actionDefinition.getProperties(),
            OptionalUtils.orElse(actionDefinition.getOutputDefinition(), null),
            actionDefinition.getMetadata(),
            OptionalUtils.orElse(actionDefinition.getProcessErrorResponse(), null), context);

    private final ApiConnectorFileStorage apiConnectorFileStorage;
    private final ObjectMapper objectMapper;

    @SuppressFBWarnings("EI")
    public ComponentDefinitionReader(ApiConnectorFileStorage apiConnectorFileStorage, ObjectMapper objectMapper) {
        this.apiConnectorFileStorage = apiConnectorFileStorage;
        this.objectMapper = objectMapper.rebuild()
            .changeDefaultNullHandling(setterInfo -> JsonSetter.Value.forValueNulls(Nulls.SKIP))
            .enable(MapperFeature.ALLOW_FINAL_FIELDS_AS_MUTATORS)
            .addMixIn(Property.class, PropertyMixIn.class)
            .addMixIn(BaseProperty.BaseValueProperty.class, PropertyMixIn.class)
            .addModules(
                createModule(ActionDefinition.class, ModifiableActionDefinition.class),
                createModule(ConnectionDefinition.class, ModifiableConnectionDefinition.class),
                createModule(ClusterElementDefinition.class, ModifiableClusterElementDefinition.class),
                createModule(TriggerDefinition.class, ModifiableTriggerDefinition.class))
            .build();
    }

    public ComponentDefinitionWrapper readComponentDefinition(ApiConnector apiConnector) {
        ComponentDsl.ModifiableComponentDefinition componentDefinition;

        componentDefinition = objectMapper.readValue(
            apiConnectorFileStorage.readApiConnectorDefinition(apiConnector.getDefinition()),
            ComponentDsl.ModifiableComponentDefinition.class);

        applyPresentation(componentDefinition, apiConnector);
        applyConnection(componentDefinition, apiConnector);

        return new ComponentDefinitionWrapper(
            componentDefinition,
            componentDefinition.getActions()
                .stream()
                .map(actionDefinition -> (ActionDefinition) new ActionDefinitionWrapper(
                    actionDefinition, PERFORM_FUNCTION_FUNCTION.apply(actionDefinition)))
                .toList());
    }

    private void applyConnection(
        ComponentDsl.ModifiableComponentDefinition componentDefinition, ApiConnector apiConnector) {

        FileEntry specificationFileEntry = apiConnector.getSpecification();
        Optional<ConnectionDefinition> connectionDefinitionOptional = componentDefinition.getConnection();

        if (specificationFileEntry == null || connectionDefinitionOptional.isEmpty()) {
            return;
        }

        ModifiableConnectionDefinition connectionDefinition =
            (ModifiableConnectionDefinition) connectionDefinitionOptional.get();

        OpenApiConnection openApiConnection = OpenApiConnection.of(
            apiConnectorFileStorage.readApiConnectorSpecification(specificationFileEntry));

        List<String> serverUrls = openApiConnection.serverUrls();

        if (!serverUrls.isEmpty()) {
            String defaultServerUrl = serverUrls.getFirst();

            if (serverUrls.size() == 1) {
                connectionDefinition.baseUri((connectionParameters, context) -> defaultServerUrl);
            } else {
                connectionDefinition.baseUri(
                    (connectionParameters, context) -> StringUtils.removeEnd(
                        connectionParameters.getString(ConnectionDefinition.BASE_URI, defaultServerUrl), "/"));
            }
        }

        for (Authorization authorization : connectionDefinition.getAuthorizations()) {
            OAuth2Flow oAuth2Flow = openApiConnection.fetchOAuth2Flow(authorization.getType());

            if (oAuth2Flow != null) {
                applyOAuth2Flow((ModifiableAuthorization) authorization, oAuth2Flow);
            }
        }
    }

    private static void applyOAuth2Flow(ModifiableAuthorization authorization, OAuth2Flow oAuth2Flow) {
        String authorizationUrl = oAuth2Flow.authorizationUrl();
        String refreshUrl = oAuth2Flow.refreshUrl();
        Map<String, Boolean> scopes = oAuth2Flow.scopes();
        String tokenUrl = oAuth2Flow.tokenUrl();

        if (authorizationUrl != null) {
            authorization.authorizationUrl((connectionParameters, context) -> authorizationUrl);
        }

        if (refreshUrl != null) {
            authorization.refreshUrl((connectionParameters, context) -> refreshUrl);
        }

        if (!scopes.isEmpty()) {
            authorization.scopes((connectionParameters, context) -> scopes);
        }

        if (tokenUrl != null) {
            authorization.tokenUrl((connectionParameters, context) -> tokenUrl);
        }
    }

    private static void applyPresentation(
        ComponentDsl.ModifiableComponentDefinition componentDefinition, ApiConnector apiConnector) {

        String description = apiConnector.getDescription();
        String icon = apiConnector.getIcon();
        String title = apiConnector.getTitle();

        if (StringUtils.isNotBlank(description)) {
            componentDefinition.description(description);
        }

        if (StringUtils.isNotBlank(icon) && !StringUtils.startsWith(icon, CLASSPATH_ICON_PREFIX)) {
            componentDefinition.icon(icon);
        }

        if (StringUtils.isNotBlank(title)) {
            componentDefinition.title(title);
        }
    }

    private <T> JacksonModule createModule(Class<T> abstractType, Class<? extends T> concreteType) {
        SimpleModule simpleModule = new SimpleModule();

        simpleModule.addAbstractTypeMapping(abstractType, concreteType);

        return simpleModule;
    }

    @JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.EXISTING_PROPERTY,
        property = "type",
        visible = true)
    @JsonSubTypes({
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableArrayProperty.class, name = "ARRAY"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableBooleanProperty.class, name = "BOOLEAN"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableDateProperty.class, name = "DATE"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableDateTimeProperty.class, name = "DATE_TIME"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableDynamicPropertiesProperty.class, name = "DYNAMIC_PROPERTIES"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableFileEntryProperty.class, name = "FILE_ENTRY"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableIntegerProperty.class, name = "INTEGER"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableNumberProperty.class, name = "NUMBER"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableNullProperty.class, name = "NULL"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableObjectProperty.class, name = "OBJECT"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableStringProperty.class, name = "STRING"),
        @JsonSubTypes.Type(value = ComponentDsl.ModifiableTimeProperty.class, name = "TIME"),
    })
    @SuppressFBWarnings("NM_SAME_SIMPLE_NAME_AS_SUPERCLASS")
    public abstract static class PropertyMixIn {
    }
}

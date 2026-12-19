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

package com.bytechef.platform.component.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.tool.ToolStateVisibilityMetrics;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class LookupTriggerPropertyOptionsToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    private final PropertyOptionsResolver resolver = new PropertyOptionsResolver(
        new SecurityContextRehydrator(mock(UserService.class), mock(AuthorityService.class)));

    private ToolContext toolContext() {
        return new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(1L)
                .environmentId(0L)
                .conversationId("thread-1")
                .build()
                .toToolContext());
    }

    private static void stubValidTrigger(
        TriggerDefinitionService service, String component, int version, String trigger, String... propertyNames) {

        TriggerDefinition listed = mock(TriggerDefinition.class);

        when(listed.getName()).thenReturn(trigger);
        when(service.getTriggerDefinitions(component, version)).thenReturn(List.of(listed));

        TriggerDefinition fetched = mock(TriggerDefinition.class);

        List<Property> properties = new ArrayList<>();

        for (String name : propertyNames) {
            Property property = mock(Property.class);

            when(property.getName()).thenReturn(name);

            properties.add(property);
        }

        when(fetched.getProperties()).thenAnswer(invocation -> properties);
        when(service.getTriggerDefinition(component, version, trigger)).thenReturn(fetched);
    }

    @Test
    void testRejectsAConnectionTheScopedCallerDoesNotOwnBeforeAnyLookup() throws Exception {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);
        TriggerDefinitionFacade facade = mock(TriggerDefinitionFacade.class);

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, facade, resolver, mock(ToolStateVisibilityMetrics.class),
            ScopedConnectionTestFixtures.newGuardEntitledTo(List.of(42L)));

        String result = callback.call(
            "{\"componentName\":\"slack\",\"triggerName\":\"newMessage\",\"propertyName\":\"channel\"," +
                "\"connectionId\":900}",
            ScopedConnectionTestFixtures.scopedToolContext());

        assertThat(result).contains(ScopedConnectionGuard.NOT_ENTITLED_MESSAGE);

        verifyNoInteractions(service, facade);
    }

    @Test
    void testReturnsNoOptionsWhenPropertyHasNoDataSource() throws Exception {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);

        stubValidTrigger(service, "slack", 1, "newMessage", "text");
        when(service.propertyHasOptionsDataSource("slack", 1, "newMessage", "text")).thenReturn(false);

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, mock(TriggerDefinitionFacade.class), resolver, mock(ToolStateVisibilityMetrics.class),
            mock(ScopedConnectionGuard.class));

        String result = callback.call(
            "{\"componentName\":\"slack\",\"triggerName\":\"newMessage\",\"propertyName\":\"text\"}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("no_options_for_property");
    }

    @Test
    void testReturnsDependencyMissingWhenSiblingAbsent() throws Exception {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);

        stubValidTrigger(service, "googleSheets", 1, "newRow", "sheetName");
        when(service.propertyHasOptionsDataSource("googleSheets", 1, "newRow", "sheetName")).thenReturn(true);
        when(service.getPropertyLookupDependsOn("googleSheets", 1, "newRow", "sheetName"))
            .thenReturn(List.of("spreadsheetId"));

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, mock(TriggerDefinitionFacade.class), resolver, mock(ToolStateVisibilityMetrics.class),
            mock(ScopedConnectionGuard.class));

        String result = callback.call(
            "{\"componentName\":\"googleSheets\",\"triggerName\":\"newRow\",\"propertyName\":\"sheetName\"}",
            toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("dependency_missing");
        assertThat(node.get("missing")
            .get(0)
            .asText()).isEqualTo("spreadsheetId");
    }

    @Test
    void testReturnsConnectionRequiredWhenConnectionMissing() throws Exception {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);

        stubValidTrigger(service, "slack", 1, "newMessage", "channel");
        when(service.propertyHasOptionsDataSource("slack", 1, "newMessage", "channel")).thenReturn(true);
        when(service.getPropertyLookupDependsOn("slack", 1, "newMessage", "channel")).thenReturn(List.of());
        when(service.triggerDefinesConnection("slack", 1, "newMessage")).thenReturn(true);

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, mock(TriggerDefinitionFacade.class), resolver, mock(ToolStateVisibilityMetrics.class),
            mock(ScopedConnectionGuard.class));

        String result = callback.call(
            "{\"componentName\":\"slack\",\"triggerName\":\"newMessage\",\"propertyName\":\"channel\"}",
            toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("connection_required");
    }

    @Test
    void testReturnsCappedOptionsAndTruncatedFlagOnSuccess() throws Exception {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);
        TriggerDefinitionFacade facade = mock(TriggerDefinitionFacade.class);

        stubValidTrigger(service, "slack", 1, "newMessage", "channel");
        when(service.propertyHasOptionsDataSource("slack", 1, "newMessage", "channel")).thenReturn(true);
        when(service.getPropertyLookupDependsOn("slack", 1, "newMessage", "channel")).thenReturn(List.of());
        when(service.triggerDefinesConnection("slack", 1, "newMessage")).thenReturn(true);

        List<Option> options = new ArrayList<>();

        for (int i = 0; i < 30; i++) {
            Option option = mock(Option.class);

            when(option.getLabel()).thenReturn("#channel" + i);
            when(option.getValue()).thenReturn("C" + i);

            options.add(option);
        }

        when(facade.executeOptions(
            eq("slack"), anyInt(), eq("newMessage"), eq("channel"), any(), any(), any(), eq(42L)))
                .thenReturn(options);

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, facade, resolver, mock(ToolStateVisibilityMetrics.class), mock(ScopedConnectionGuard.class));

        String result = callback.call(
            "{\"componentName\":\"slack\",\"triggerName\":\"newMessage\",\"propertyName\":\"channel\","
                + "\"connectionId\":42}",
            toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("triggerName")
            .asText()).isEqualTo("newMessage");
        assertThat(node.get("options")
            .size()).isEqualTo(25);
        assertThat(node.get("truncated")
            .asBoolean()).isTrue();
    }

    @Test
    void testReturnsTriggerNotFoundWithValidNames() throws Exception {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);

        TriggerDefinition real = mock(TriggerDefinition.class);

        when(real.getName()).thenReturn("newMessage");
        when(service.getTriggerDefinitions("slack", 1)).thenReturn(List.of(real));

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, mock(TriggerDefinitionFacade.class), resolver, mock(ToolStateVisibilityMetrics.class),
            mock(ScopedConnectionGuard.class));

        String result = callback.call(
            "{\"componentName\":\"slack\",\"triggerName\":\"onMessage\",\"propertyName\":\"channel\"}",
            toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("trigger_not_found");
        assertThat(node.get("valid")
            .get(0)
            .asText()).isEqualTo("newMessage");
    }

    @Test
    void testReturnsPropertyNotFoundWithValidNames() throws Exception {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);

        stubValidTrigger(service, "slack", 1, "newMessage", "channel", "text");

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, mock(TriggerDefinitionFacade.class), resolver, mock(ToolStateVisibilityMetrics.class),
            mock(ScopedConnectionGuard.class));

        String result = callback.call(
            "{\"componentName\":\"slack\",\"triggerName\":\"newMessage\",\"propertyName\":\"channelId\"}",
            toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("property_not_found");

        List<String> validNames = new ArrayList<>();

        node.get("valid")
            .forEach(name -> validNames.add(name.asText()));

        assertThat(validNames).contains("channel");
    }

    @Test
    void testRejectsAComponentOutsideTheAllowListBeforeAnyLookup() {
        TriggerDefinitionService service = mock(TriggerDefinitionService.class);
        TriggerDefinitionFacade facade = mock(TriggerDefinitionFacade.class);

        LookupTriggerPropertyOptionsToolCallback callback = new LookupTriggerPropertyOptionsToolCallback(
            service, facade, resolver, mock(ToolStateVisibilityMetrics.class), mock(ScopedConnectionGuard.class));

        Map<String, Object> context = AgentToolInvocationContext.builder()
            .workspaceId(1L)
            .userId(10L)
            .environmentId(0L)
            .conversationId("thread-1")
            .build()
            .toToolContext();

        context.put(AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of("slack"));

        String result = callback.call(
            "{\"componentName\":\"hubspot\",\"triggerName\":\"newContact\",\"propertyName\":\"owner\"}",
            new ToolContext(context));

        assertThat(result).contains("This chat can't use hubspot");

        verifyNoInteractions(service, facade);
    }
}

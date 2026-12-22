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

package com.bytechef.ai.mcp.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.domain.ManagementMcpTool;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSection;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSettings;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
class ManagementMcpToolServiceTest {

    private static final String PROPERTY_KEY = "mcp.server.tools";

    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final PropertyService propertyService = mock(PropertyService.class);
    private final List<McpServerToolCallbackContributor> contributors = new ArrayList<>();

    private ManagementMcpToolService managementMcpToolService;

    @BeforeEach
    void beforeEach() {
        contributors.add(new StubContributor(List.of("getProject", "createProject")));
        contributors.add(new StubContributor(List.of("deleteProject", "publishProject", "getProject")));

        managementMcpToolService = new ManagementMcpToolServiceImpl(
            applicationProperties, contributors, propertyService);
    }

    @Test
    void testGetToolsAppliesAreaAndTitle() {
        List<ManagementMcpTool> tools = managementMcpToolService.getTools();

        assertThat(tools)
            .extracting(ManagementMcpTool::name)
            .containsExactly("createProject", "deleteProject", "getProject", "publishProject");
        assertThat(tools)
            .extracting(ManagementMcpTool::area)
            .containsOnly(ManagementMcpToolArea.CORE);
        assertThat(tools.get(1)
            .title()).isEqualTo("Delete project");
        assertThat(tools.get(1)
            .description()).isEqualTo("deleteProject description");
    }

    @Test
    void testGetToolsTakesAdminOnlyFromTheContributor() {
        assertThat(managementMcpToolService.getTools())
            .filteredOn(ManagementMcpTool::adminOnly)
            .extracting(ManagementMcpTool::name)
            .containsExactly("publishProject");
    }

    @Test
    void testGetSettingsWhenPropertyMissingReturnsEmpty() {
        when(propertyService.fetchProperty(PROPERTY_KEY, Property.Scope.PLATFORM, null)).thenReturn(Optional.empty());

        assertThat(managementMcpToolService.getSettings()).isEqualTo(ManagementMcpToolSettings.empty());
    }

    @Test
    void testGetSettingsIgnoresMalformedValues() {
        mockStoredSettings(Map.of("disabledAreas", "DATA_TABLES"));

        assertThat(managementMcpToolService.getSettings()).isEqualTo(ManagementMcpToolSettings.empty());
    }

    @Test
    void testUpdateSettingsKeepsNamesOfToolsThatAreNotRegistered() {
        assertThat(updateSettings(Map.of(),
            new ManagementMcpToolSettings(Set.of(), Set.of(), Set.of("gone", "deleteProject", "getProject"))))
                .isEqualTo(Map.of(
                    "disabledSections", List.of(), "disabledAreas", List.of(), "disabledToolNames",
                    List.of("deleteProject", "getProject", "gone")));
    }

    @Test
    void testGetToolsTakesTheAreaFromTheContributor() {
        contributors.add(
            new StubContributor(List.of("listDataTables", "deleteDataTable"), ManagementMcpToolArea.DATA_TABLES));

        assertThat(managementMcpToolService.getTools())
            .filteredOn(tool -> tool.name()
                .contains("DataTable"))
            .extracting(ManagementMcpTool::area)
            .containsOnly(ManagementMcpToolArea.DATA_TABLES);
        assertThat(managementMcpToolService.getTools())
            .filteredOn(tool -> tool.name()
                .contains("Project"))
            .extracting(ManagementMcpTool::area)
            .containsOnly(ManagementMcpToolArea.CORE);
    }

    @Test
    void testGetToolsTakesAToolAreaOverrideFromTheContributor() {
        contributors.add(new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(new StubToolCallback("buildWorkflow"), new StubToolCallback("buildAiAgent"));
            }

            @Override
            public ManagementMcpToolArea getToolArea(String toolName) {
                return toolName.equals("buildAiAgent") ? ManagementMcpToolArea.AI_AGENTS : ManagementMcpToolArea.CORE;
            }
        });

        assertThat(managementMcpToolService.getTools())
            .filteredOn(tool -> tool.name()
                .startsWith("build"))
            .extracting(ManagementMcpTool::name, ManagementMcpTool::area)
            .containsExactlyInAnyOrder(
                tuple("buildWorkflow", ManagementMcpToolArea.CORE),
                tuple("buildAiAgent", ManagementMcpToolArea.AI_AGENTS));
    }

    @Test
    void testGetEnabledToolNamesHidesViewToolsOfAnOffArea() {
        contributors.add(
            new StubContributor(List.of("listDataTables", "deleteDataTable"), ManagementMcpToolArea.DATA_TABLES));

        mockStoredSettings(Map.of("disabledAreas", List.of("DATA_TABLES")));

        assertThat(managementMcpToolService.getEnabledToolNames())
            .doesNotContain("listDataTables", "deleteDataTable")
            .contains("getProject", "createProject", "deleteProject");
    }

    @Test
    void testNewToolInAnOffAreaComesInOff() {
        contributors.add(new StubContributor(List.of("listDataTables"), ManagementMcpToolArea.DATA_TABLES));

        mockStoredSettings(Map.of("disabledAreas", List.of("DATA_TABLES")));

        assertThat(managementMcpToolService.getEnabledToolNames()).doesNotContain("listDataTables");

        contributors.add(new StubContributor(List.of("exportDataTable"), ManagementMcpToolArea.DATA_TABLES));

        ManagementMcpToolService upgradedManagementMcpToolService = new ManagementMcpToolServiceImpl(
            applicationProperties, contributors, propertyService);

        assertThat(upgradedManagementMcpToolService.getEnabledToolNames())
            .doesNotContain("listDataTables", "exportDataTable")
            .contains("getProject");
    }

    @Test
    void testGetSettingsIgnoresCoreInDisabledAreas() {
        mockStoredSettings(Map.of("disabledAreas", List.of("CORE", "UNKNOWN", "DATA_TABLES")));

        assertThat(managementMcpToolService.getSettings()
            .disabledAreas()).containsExactly(ManagementMcpToolArea.DATA_TABLES);
    }

    @Test
    void testGetSettingsWithoutDisabledAreasReadsAllAreasOn() {
        mockStoredSettings(Map.of("disabledToolNames", List.of("deleteProject")));

        ManagementMcpToolSettings settings = managementMcpToolService.getSettings();

        assertThat(settings.disabledAreas()).isEmpty();
        assertThat(settings.disabledToolNames()).containsExactly("deleteProject");
    }

    @Test
    void testGetSettingsIgnoresStoredDisabledGroups() {
        mockStoredSettings(Map.of("disabledGroups", List.of("DELETE"), "disabledToolNames", List.of("deleteProject")));

        assertThat(managementMcpToolService.getSettings())
            .isEqualTo(new ManagementMcpToolSettings(Set.of(), Set.of(), Set.of("deleteProject")));
        assertThat(managementMcpToolService.getEnabledToolNames()).contains("publishProject");
    }

    @Test
    void testReadToolSwitchedOffByNameIsOff() {
        mockStoredSettings(Map.of("disabledToolNames", List.of("getProject")));

        assertThat(managementMcpToolService.getEnabledToolNames())
            .doesNotContain("getProject")
            .contains("createProject");
    }

    @Test
    void testUpdateSettingsKeepsDisabledAreasAndDropsCore() {
        assertThat(updateSettings(Map.of(), new ManagementMcpToolSettings(
            Set.of(), Set.of(ManagementMcpToolArea.CORE, ManagementMcpToolArea.DATA_TABLES),
            Set.of("createProject"))))
                .isEqualTo(Map.of(
                    "disabledSections", List.of(), "disabledAreas", List.of("DATA_TABLES"), "disabledToolNames",
                    List.of("createProject")));
    }

    @Test
    void testGetSettingsWithoutDisabledSectionsReadsAllSectionsOn() {
        mockStoredSettings(Map.of("disabledAreas", List.of("EMBEDDED", "DATA_TABLES")));

        ManagementMcpToolSettings settings = managementMcpToolService.getSettings();

        assertThat(settings.disabledSections()).isEmpty();
        assertThat(settings.disabledAreas()).containsExactly(ManagementMcpToolArea.DATA_TABLES);
    }

    @Test
    void testGetSettingsIgnoresPlatformSection() {
        mockStoredSettings(Map.of("disabledSections", List.of("PLATFORM", "UNKNOWN", "EMBEDDED")));

        assertThat(managementMcpToolService.getSettings()
            .disabledSections()).containsExactly(ManagementMcpToolSection.EMBEDDED);
    }

    @Test
    void testIsEnabledIsFalseInAnOffSection() {
        addSectionContributors();

        mockStoredSettings(Map.of("disabledSections", List.of("AUTOMATION")));

        assertThat(managementMcpToolService.getEnabledToolNames())
            .contains("getEmbeddedIntegration", "getComponent", "createComponentDraft")
            .doesNotContain("getProject", "createProject");
    }

    @Test
    void testPlatformToolsStayWhenBothSectionsAreOffButFollowTheirOwnSwitch() {
        addSectionContributors();

        mockStoredSettings(Map.of("disabledSections", List.of("AUTOMATION", "EMBEDDED")));

        assertThat(managementMcpToolService.getEnabledToolNames())
            .containsExactlyInAnyOrder("getComponent", "createComponentDraft");

        mockStoredSettings(
            Map.of(
                "disabledSections", List.of("AUTOMATION", "EMBEDDED"), "disabledToolNames",
                List.of("createComponentDraft")));

        assertThat(managementMcpToolService.getEnabledToolNames()).containsExactly("getComponent");

        mockStoredSettings(
            Map.of(
                "disabledSections", List.of("AUTOMATION", "EMBEDDED"), "disabledToolNames",
                List.of("getComponent", "createComponentDraft")));

        assertThat(managementMcpToolService.getEnabledToolNames()).isEmpty();
    }

    @Test
    void testUpdateSettingsWritesThreeKeys() {
        assertThat(updateSettings(Map.of(), new ManagementMcpToolSettings(
            Set.of(ManagementMcpToolSection.PLATFORM, ManagementMcpToolSection.EMBEDDED), Set.of(),
            Set.of("getProject"))))
                .isEqualTo(Map.of(
                    "disabledSections", List.of("EMBEDDED"), "disabledAreas", List.of(), "disabledToolNames",
                    List.of("getProject")));
    }

    @Test
    void testUpdateSettingsKeepsStoredNamesOfUnknownSectionsAndAreas() {
        Map<String, ?> storedValue = Map.of(
            "disabledSections", List.of("NEWER_SECTION", "EMBEDDED"), "disabledAreas",
            List.of("NEWER_AREA", "DATA_TABLES"));

        assertThat(updateSettings(storedValue, ManagementMcpToolSettings.empty()))
            .isEqualTo(
                Map.of(
                    "disabledSections", List.of("NEWER_SECTION"), "disabledAreas", List.of("NEWER_AREA"),
                    "disabledToolNames", List.of()));
    }

    @Test
    void testUpdateSettingsChangesTheStoredSettings() {
        Map<String, ?> storedValue = Map.of("disabledToolNames", List.of("deleteProject"));
        List<ManagementMcpToolSettings> storedSettings = new ArrayList<>();

        managementMcpToolService.updateSettings(settings -> {
            storedSettings.add(settings);

            return settings;
        });

        captureValueUpdater().apply(storedValue);

        assertThat(storedSettings)
            .containsExactly(new ManagementMcpToolSettings(Set.of(), Set.of(), Set.of("deleteProject")));
    }

    private Map<String, ?> updateSettings(Map<String, ?> storedValue, ManagementMcpToolSettings settings) {
        managementMcpToolService.updateSettings(storedSettings -> settings);

        return captureValueUpdater().apply(storedValue);
    }

    @SuppressWarnings("unchecked")
    private UnaryOperator<Map<String, ?>> captureValueUpdater() {
        ArgumentCaptor<UnaryOperator<Map<String, ?>>> argumentCaptor = ArgumentCaptor.forClass(UnaryOperator.class);

        verify(propertyService).updateValue(
            eq(PROPERTY_KEY), argumentCaptor.capture(), eq(Property.Scope.PLATFORM), isNull());

        return argumentCaptor.getValue();
    }

    @Test
    void testGetToolsLeavesOutToolsOfADisabledPlatformType() {
        addSectionContributors();

        ApplicationProperties.Automation automation = applicationProperties.getAutomation();

        automation.setEnabled(false);

        ManagementMcpToolService embeddedManagementMcpToolService = new ManagementMcpToolServiceImpl(
            applicationProperties, contributors, propertyService);

        assertThat(embeddedManagementMcpToolService.getTools())
            .extracting(ManagementMcpTool::name)
            .containsExactlyInAnyOrder("getEmbeddedIntegration", "getComponent", "createComponentDraft");
    }

    @Test
    void testGetToolsLeavesOutEmbeddedToolsWhenEmbeddedIsDisabled() {
        addSectionContributors();

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        embedded.setEnabled(false);

        ManagementMcpToolService automationManagementMcpToolService = new ManagementMcpToolServiceImpl(
            applicationProperties, contributors, propertyService);

        assertThat(automationManagementMcpToolService.getTools())
            .extracting(ManagementMcpTool::name)
            .contains("getComponent", "createComponentDraft", "getProject")
            .doesNotContain("getEmbeddedIntegration");
        assertThat(automationManagementMcpToolService.getEnabledToolNames())
            .contains("getComponent", "createComponentDraft", "getProject")
            .doesNotContain("getEmbeddedIntegration");
    }

    @Test
    void testGetToolsKeepsPlatformWideToolsWhenAutomationIsDisabled() {
        contributors.add(
            new McpServerToolCallbackContributor() {

                @Override
                public List<ToolCallback> getToolCallbacks() {
                    return List.of(new StubToolCallback("createCustomComponent"));
                }

                @Override
                public boolean isPlatformWide() {
                    return true;
                }
            });

        ApplicationProperties.Automation automation = applicationProperties.getAutomation();

        automation.setEnabled(false);

        ManagementMcpToolService embeddedManagementMcpToolService = new ManagementMcpToolServiceImpl(
            applicationProperties, contributors, propertyService);

        assertThat(embeddedManagementMcpToolService.getTools())
            .extracting(ManagementMcpTool::name)
            .containsExactly("createCustomComponent");
    }

    private void addSectionContributors() {
        contributors.add(
            new StubContributor(
                List.of("getEmbeddedIntegration"), ManagementMcpToolArea.CORE, Set.of(PlatformType.EMBEDDED)));
        contributors.add(
            new StubContributor(
                List.of("getComponent", "createComponentDraft"), ManagementMcpToolArea.CORE,
                Set.of(PlatformType.AUTOMATION, PlatformType.EMBEDDED)));
    }

    private void mockStoredSettings(Map<String, ?> value) {
        Property property = new Property();

        property.setValue(value);

        when(propertyService.fetchProperty(PROPERTY_KEY, Property.Scope.PLATFORM, null))
            .thenReturn(Optional.of(property));
    }

    private record StubContributor(
        List<String> toolNames, ManagementMcpToolArea area, Set<PlatformType> platformTypes)
        implements McpServerToolCallbackContributor {

        StubContributor(List<String> toolNames) {
            this(toolNames, ManagementMcpToolArea.CORE);
        }

        StubContributor(List<String> toolNames, ManagementMcpToolArea area) {
            this(toolNames, area, Set.of(PlatformType.AUTOMATION));
        }

        @Override
        public Set<PlatformType> getPlatformTypes(String toolName) {
            return Set.copyOf(platformTypes);
        }

        @Override
        public ManagementMcpToolArea getToolArea() {
            return area;
        }

        @Override
        public List<ToolCallback> getToolCallbacks() {
            return toolNames.stream()
                .map(StubToolCallback::new)
                .map(ToolCallback.class::cast)
                .toList();
        }

        @Override
        public boolean isAdminRequired(String toolName) {
            return "publishProject".equals(toolName);
        }
    }

    private record StubToolCallback(String name) implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return DefaultToolDefinition.builder()
                .name(name)
                .description(name + " description")
                .inputSchema("{}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return "";
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            return "";
        }
    }
}

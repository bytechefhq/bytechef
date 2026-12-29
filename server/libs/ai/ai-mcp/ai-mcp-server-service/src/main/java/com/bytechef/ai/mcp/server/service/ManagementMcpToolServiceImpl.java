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

import com.bytechef.ai.mcp.server.domain.ManagementMcpTool;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSection;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSettings;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class ManagementMcpToolServiceImpl implements ManagementMcpToolService {

    static final String DISABLED_AREAS = "disabledAreas";
    static final String DISABLED_SECTIONS = "disabledSections";
    static final String DISABLED_TOOL_NAMES = "disabledToolNames";
    static final String PROPERTY_KEY = "mcp.server.tools";

    private final Set<PlatformType> enabledPlatformTypes;
    private final List<McpServerToolCallbackContributor> mcpServerToolCallbackContributors;
    private final PropertyService propertyService;
    private volatile @Nullable List<ManagementMcpTool> tools;

    @SuppressFBWarnings("EI")
    public ManagementMcpToolServiceImpl(
        ApplicationProperties applicationProperties,
        List<McpServerToolCallbackContributor> mcpServerToolCallbackContributors, PropertyService propertyService) {

        this.enabledPlatformTypes = getEnabledPlatformTypes(applicationProperties);
        this.mcpServerToolCallbackContributors = mcpServerToolCallbackContributors;
        this.propertyService = propertyService;
    }

    @Override
    public Set<String> getEnabledToolNames() {
        ManagementMcpToolSettings settings = getSettings();

        return getTools().stream()
            .filter(tool -> isEnabled(tool, settings))
            .map(ManagementMcpTool::name)
            .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public ManagementMcpToolSettings getSettings() {
        return propertyService.fetchProperty(PROPERTY_KEY, Property.Scope.PLATFORM, null)
            .map(property -> toSettings(property.getValue()))
            .orElseGet(ManagementMcpToolSettings::empty);
    }

    @Override
    public List<ManagementMcpTool> getTools() {
        List<ManagementMcpTool> currentTools = tools;

        if (currentTools == null) {
            currentTools = collectTools();

            tools = currentTools;
        }

        return currentTools;
    }

    @Override
    public boolean isEnabled(ManagementMcpTool tool, ManagementMcpToolSettings settings) {
        ManagementMcpToolSection section = tool.section();
        Set<ManagementMcpToolSection> disabledSections = settings.disabledSections();

        if (!section.isAlwaysOn() && disabledSections.contains(section)) {
            return false;
        }

        ManagementMcpToolArea area = tool.area();
        Set<ManagementMcpToolArea> disabledAreas = settings.disabledAreas();

        if (!area.isAlwaysOn() && disabledAreas.contains(area)) {
            return false;
        }

        Set<String> disabledToolNames = settings.disabledToolNames();

        return !disabledToolNames.contains(tool.name());
    }

    @Override
    public void updateSettings(UnaryOperator<ManagementMcpToolSettings> settingsUpdater) {
        propertyService.updateValue(
            PROPERTY_KEY, value -> toValue(settingsUpdater.apply(toSettings(value)), value), Property.Scope.PLATFORM,
            null);
    }

    private List<ManagementMcpTool> collectTools() {
        Map<String, ManagementMcpTool> tools = new LinkedHashMap<>();

        for (McpServerToolCallbackContributor contributor : mcpServerToolCallbackContributors) {
            for (ToolCallback toolCallback : contributor.getToolCallbacks()) {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                String name = toolDefinition.name();

                if (tools.containsKey(name)) {
                    continue;
                }

                Set<PlatformType> platformTypes = contributor.getPlatformTypes(name);

                if (!contributor.isPlatformWide() && Collections.disjoint(platformTypes, enabledPlatformTypes)) {
                    continue;
                }

                tools.put(
                    name,
                    new ManagementMcpTool(
                        name, toTitle(name), toolDefinition.description(), contributor.getToolArea(name),
                        contributor.isAdminRequired(name), platformTypes));
            }
        }

        List<ManagementMcpTool> sortedTools = new ArrayList<>(tools.values());

        sortedTools.sort(Comparator.comparing(ManagementMcpTool::name));

        return List.copyOf(sortedTools);
    }

    private static Set<PlatformType> getEnabledPlatformTypes(ApplicationProperties applicationProperties) {
        Set<PlatformType> enabledPlatformTypes = EnumSet.noneOf(PlatformType.class);

        ApplicationProperties.Automation automation = applicationProperties.getAutomation();

        if (automation.isEnabled()) {
            enabledPlatformTypes.add(PlatformType.AUTOMATION);
        }

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        if (embedded.isEnabled()) {
            enabledPlatformTypes.add(PlatformType.EMBEDDED);
        }

        return enabledPlatformTypes;
    }

    private static @Nullable ManagementMcpToolArea toArea(String areaName) {
        for (ManagementMcpToolArea area : ManagementMcpToolArea.values()) {
            if (area.name()
                .equals(areaName)) {
                return area;
            }
        }

        return null;
    }

    private static ManagementMcpToolSettings toSettings(Map<String, ?> value) {
        Set<ManagementMcpToolSection> disabledSections = EnumSet.noneOf(ManagementMcpToolSection.class);

        for (String sectionName : toStrings(value.get(DISABLED_SECTIONS))) {
            ManagementMcpToolSection section = toSection(sectionName);

            if (section != null && !section.isAlwaysOn()) {
                disabledSections.add(section);
            }
        }

        Set<ManagementMcpToolArea> disabledAreas = EnumSet.noneOf(ManagementMcpToolArea.class);

        for (String areaName : toStrings(value.get(DISABLED_AREAS))) {
            ManagementMcpToolArea area = toArea(areaName);

            if (area != null && !area.isAlwaysOn()) {
                disabledAreas.add(area);
            }
        }

        return new ManagementMcpToolSettings(
            disabledSections, disabledAreas, toStrings(value.get(DISABLED_TOOL_NAMES)));
    }

    private static Map<String, ?> toValue(ManagementMcpToolSettings settings, Map<String, ?> storedValue) {
        Set<String> disabledSections = new TreeSet<>();

        for (String sectionName : toStrings(storedValue.get(DISABLED_SECTIONS))) {
            if (toSection(sectionName) == null) {
                disabledSections.add(sectionName);
            }
        }

        for (ManagementMcpToolSection section : settings.disabledSections()) {
            if (!section.isAlwaysOn()) {
                disabledSections.add(section.name());
            }
        }

        Set<String> disabledAreas = new TreeSet<>();

        for (String areaName : toStrings(storedValue.get(DISABLED_AREAS))) {
            if (toArea(areaName) == null) {
                disabledAreas.add(areaName);
            }
        }

        for (ManagementMcpToolArea area : settings.disabledAreas()) {
            if (!area.isAlwaysOn()) {
                disabledAreas.add(area.name());
            }
        }

        Set<String> disabledToolNames = new TreeSet<>(settings.disabledToolNames());

        return Map.of(
            DISABLED_SECTIONS, List.copyOf(disabledSections), DISABLED_AREAS, List.copyOf(disabledAreas),
            DISABLED_TOOL_NAMES, List.copyOf(disabledToolNames));
    }

    private static @Nullable ManagementMcpToolSection toSection(String sectionName) {
        for (ManagementMcpToolSection section : ManagementMcpToolSection.values()) {
            if (section.name()
                .equals(sectionName)) {

                return section;
            }
        }

        return null;
    }

    private static Set<String> toStrings(@Nullable Object value) {
        if (!(value instanceof List<?> list)) {
            return Set.of();
        }

        Set<String> strings = new HashSet<>();

        for (Object item : list) {
            if (item instanceof String string) {
                strings.add(string);
            }
        }

        return strings;
    }

    private static String toTitle(String toolName) {
        String[] words = toolName.split("(?<=[a-z0-9])(?=[A-Z])");

        StringBuilder sb = new StringBuilder();

        for (int index = 0; index < words.length; index++) {
            String word = words[index];

            if (index == 0) {
                sb.append(Character.toUpperCase(word.charAt(0)));
                sb.append(word.substring(1));
            } else {
                sb.append(' ');
                sb.append(word.toLowerCase(Locale.ROOT));
            }
        }

        return sb.toString();
    }
}

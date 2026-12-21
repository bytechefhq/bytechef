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

package com.bytechef.ai.mcp.server.configuration.facade;

import com.bytechef.ai.mcp.server.configuration.audit.ManagementMcpServerAuditEvents;
import com.bytechef.ai.mcp.server.configuration.dto.ManagementMcpToolAreaDTO;
import com.bytechef.ai.mcp.server.configuration.dto.ManagementMcpToolDTO;
import com.bytechef.ai.mcp.server.configuration.dto.ManagementMcpToolSectionDTO;
import com.bytechef.ai.mcp.server.domain.ManagementMcpTool;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSection;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSettings;
import com.bytechef.ai.mcp.server.service.ManagementMcpToolService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.tenant.domain.TenantKey;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class ManagementMcpServerFacadeImpl implements ManagementMcpServerFacade {

    private static final String MCP_SERVER_PROPERTY_KEY = "mcp.server";

    private final ManagementMcpToolService managementMcpToolService;
    private final PropertyService propertyService;
    private final String publicUrl;

    @SuppressFBWarnings("EI")
    public ManagementMcpServerFacadeImpl(
        ApplicationProperties applicationProperties, ManagementMcpToolService managementMcpToolService,
        PropertyService propertyService) {

        this.managementMcpToolService = managementMcpToolService;
        this.propertyService = propertyService;
        this.publicUrl = removeTrailingSlash(applicationProperties.getPublicUrl());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public String getManagementMcpServerCanonicalUrl() {
        return publicUrl + "/api/management/mcp";
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public String getManagementMcpServerUrl() {
        String secretKey = String.valueOf(TenantKey.of());

        Property property = propertyService.createPropertyIfAbsent(
            MCP_SERVER_PROPERTY_KEY, Map.of("secretKey", secretKey), Property.Scope.PLATFORM, null);

        return toManagementMcpServerUrl((String) property.get("secretKey"));
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ManagementMcpToolSectionDTO> getManagementMcpToolSections() {
        ManagementMcpToolSettings settings = managementMcpToolService.getSettings();
        List<ManagementMcpTool> tools = managementMcpToolService.getTools();

        Set<ManagementMcpToolSection> disabledSections = settings.disabledSections();

        List<ManagementMcpToolSectionDTO> sections = new ArrayList<>();

        for (ManagementMcpToolSection section : ManagementMcpToolSection.values()) {
            List<ManagementMcpTool> sectionTools = tools.stream()
                .filter(tool -> tool.section() == section)
                .toList();

            if (sectionTools.isEmpty()) {
                continue;
            }

            List<ManagementMcpToolAreaDTO> areas = section == ManagementMcpToolSection.AUTOMATION
                ? toManagementMcpToolAreaDTOs(sectionTools, settings) : List.of();

            sections.add(
                new ManagementMcpToolSectionDTO(
                    section, section.getTitle(), section.getDescription(), section.isAlwaysOn(),
                    section.isAlwaysOn() || !disabledSections.contains(section), areas,
                    sectionTools.stream()
                        .map(tool -> toManagementMcpToolDTO(tool, settings))
                        .toList()));
        }

        return sections;
    }

    @Override
    @Audited(event = ManagementMcpServerAuditEvents.MANAGEMENT_MCP_SERVER_TOOLS_UPDATED, data = {
        @AuditData(key = "area", value = "#area"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("isTenantAdmin()")
    public void updateManagementMcpToolAreaEnabled(ManagementMcpToolArea area, boolean enabled) {
        if (area.isAlwaysOn()) {
            throw new IllegalArgumentException("The " + area.getTitle() + " area is always on");
        }

        managementMcpToolService.updateSettings(settings -> {
            ManagementMcpToolSection automationSection = ManagementMcpToolSection.AUTOMATION;
            Set<ManagementMcpToolSection> disabledSections = settings.disabledSections();

            if (disabledSections.contains(automationSection)) {
                throw new IllegalArgumentException("Turn " + automationSection.getTitle() + " on to choose areas");
            }

            return new ManagementMcpToolSettings(
                disabledSections, withEnabled(settings.disabledAreas(), area, enabled), settings.disabledToolNames());
        });
    }

    @Override
    @Audited(event = ManagementMcpServerAuditEvents.MANAGEMENT_MCP_SERVER_TOOLS_UPDATED, data = {
        @AuditData(key = "toolName", value = "#toolName"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("isTenantAdmin()")
    public void updateManagementMcpToolEnabled(String toolName, boolean enabled) {
        ManagementMcpTool tool = managementMcpToolService.getTools()
            .stream()
            .filter(candidateTool -> toolName.equals(candidateTool.name()))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unknown management MCP tool: " + toolName));

        managementMcpToolService.updateSettings(settings -> {
            ManagementMcpToolSection section = tool.section();
            Set<ManagementMcpToolSection> disabledSections = settings.disabledSections();

            if (!section.isAlwaysOn() && disabledSections.contains(section)) {
                throw new IllegalArgumentException("Turn " + section.getTitle() + " on to choose single tools");
            }

            ManagementMcpToolArea area = tool.area();
            Set<ManagementMcpToolArea> disabledAreas = settings.disabledAreas();

            if (disabledAreas.contains(area)) {
                throw new IllegalArgumentException("Turn the " + area.getTitle() + " area on to choose single tools");
            }

            return new ManagementMcpToolSettings(
                disabledSections, disabledAreas, withEnabled(settings.disabledToolNames(), toolName, enabled));
        });
    }

    @Override
    @Audited(event = ManagementMcpServerAuditEvents.MANAGEMENT_MCP_SERVER_TOOLS_UPDATED, data = {
        @AuditData(key = "section", value = "#section"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("isTenantAdmin()")
    public void updateManagementMcpToolSectionEnabled(ManagementMcpToolSection section, boolean enabled) {
        if (section.isAlwaysOn()) {
            throw new IllegalArgumentException("The " + section.getTitle() + " section is always on");
        }

        managementMcpToolService.updateSettings(
            settings -> new ManagementMcpToolSettings(
                withEnabled(settings.disabledSections(), section, enabled), settings.disabledAreas(),
                settings.disabledToolNames()));
    }

    @Override
    @Audited(event = ManagementMcpServerAuditEvents.MANAGEMENT_MCP_SERVER_SECRET_KEY_ROTATED)
    @PreAuthorize("isTenantAdmin()")
    public String updateManagementMcpServerUrl() {
        String secretKey = String.valueOf(TenantKey.of());

        propertyService.save(MCP_SERVER_PROPERTY_KEY, Map.of("secretKey", secretKey), Property.Scope.PLATFORM, null);

        return toManagementMcpServerUrl(secretKey);
    }

    private ManagementMcpToolDTO toManagementMcpToolDTO(ManagementMcpTool tool, ManagementMcpToolSettings settings) {
        return new ManagementMcpToolDTO(
            tool.name(), tool.title(), tool.description(), tool.section(), tool.area(),
            managementMcpToolService.isEnabled(tool, settings), tool.adminOnly());
    }

    private List<ManagementMcpToolAreaDTO> toManagementMcpToolAreaDTOs(
        List<ManagementMcpTool> tools, ManagementMcpToolSettings settings) {

        Set<ManagementMcpToolArea> disabledAreas = settings.disabledAreas();

        List<ManagementMcpToolAreaDTO> areas = new ArrayList<>();

        for (ManagementMcpToolArea area : ManagementMcpToolArea.values()) {
            List<ManagementMcpToolDTO> areaTools = tools.stream()
                .filter(tool -> tool.area() == area)
                .map(tool -> toManagementMcpToolDTO(tool, settings))
                .toList();

            if (areaTools.isEmpty()) {
                continue;
            }

            areas.add(
                new ManagementMcpToolAreaDTO(
                    area, area.getTitle(), area.getDescription(), area.isAlwaysOn(),
                    area.isAlwaysOn() || !disabledAreas.contains(area), areaTools));
        }

        return areas;
    }

    private String toManagementMcpServerUrl(String secretKey) {
        return publicUrl + "/api/management/" + secretKey + "/mcp";
    }

    private static String removeTrailingSlash(@Nullable String url) {
        if (url == null) {
            return "";
        }

        String strippedUrl = url.strip();

        if (strippedUrl.endsWith("/")) {
            return strippedUrl.substring(0, strippedUrl.length() - 1);
        }

        return strippedUrl;
    }

    private static <T> Set<T> withEnabled(Set<T> disabledItems, T item, boolean enabled) {
        Set<T> updatedItems = new HashSet<>(disabledItems);

        if (enabled) {
            updatedItems.remove(item);
        } else {
            updatedItems.add(item);
        }

        return updatedItems;
    }
}

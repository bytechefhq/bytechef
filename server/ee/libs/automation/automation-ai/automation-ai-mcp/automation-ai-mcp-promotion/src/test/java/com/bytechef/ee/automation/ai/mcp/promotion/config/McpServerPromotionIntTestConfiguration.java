/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.promotion.config;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRolesChangeDTO;
import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestConfiguration;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.web.McpServerTypeDefinition;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = {
        "com.bytechef.automation.ai.mcp", "com.bytechef.automation.configuration",
        "com.bytechef.commons.util", "com.bytechef.ee.automation.ai.mcp.promotion",
        "com.bytechef.ee.automation.configuration.promotion", "com.bytechef.ee.automation.promotion.facade",
        "com.bytechef.encryption", "com.bytechef.jackson.config",
        "com.bytechef.platform.category", "com.bytechef.platform.configuration.workflow.diff",
        "com.bytechef.platform.connection", "com.bytechef.platform.mcp", "com.bytechef.platform.tag"
    },
    excludeFilters = @Filter(
        type = FilterType.REGEX,
        pattern = "com\\.bytechef\\.automation\\.configuration\\.facade\\.AutomationSearchFacadeImpl"))
@EnableAutoConfiguration
@Import(AutomationMethodSecurityConfiguration.class)
@Configuration
public class McpServerPromotionIntTestConfiguration {

    @Bean
    McpServerTypeDefinition automationMcpServerTypeDefinition() {
        return new McpServerTypeDefinition() {

            @Override
            public PlatformType getType() {
                return PlatformType.AUTOMATION;
            }

            @Override
            public boolean isSharedAdministration() {
                return true;
            }

            @Override
            public String resolvePath(String secretKey) {
                return "/api/automation/" + secretKey + "/mcp";
            }
        };
    }

    @Bean
    McpComponentRoleService mcpComponentRoleService() {
        return new InMemoryMcpComponentRoleService();
    }

    @Bean
    WorkspaceDataTableFacade workspaceDataTableFacade() {
        return mock(WorkspaceDataTableFacade.class);
    }

    private static final class InMemoryMcpComponentRoleService implements McpComponentRoleService {

        private final Map<Long, List<RequiredRoleDTO>> requiredRolesByMcpComponentId = new HashMap<>();

        @Override
        public long countByCustomRoleId(long customRoleId) {
            return 0;
        }

        @Override
        public Map<Long, List<RequiredRoleDTO>> getRequiredRoles(Collection<Long> mcpComponentIds) {
            Map<Long, List<RequiredRoleDTO>> requiredRoles = new HashMap<>(requiredRolesByMcpComponentId);

            requiredRoles.keySet()
                .retainAll(mcpComponentIds);

            return requiredRoles;
        }

        @Override
        public RequiredRolesChangeDTO updateRequiredRoles(long mcpComponentId, List<RequiredRoleDTO> requiredRoles) {
            List<RequiredRoleDTO> previousRoles =
                requiredRolesByMcpComponentId.getOrDefault(mcpComponentId, List.of());

            if (requiredRoles.isEmpty()) {
                requiredRolesByMcpComponentId.remove(mcpComponentId);
            } else {
                requiredRolesByMcpComponentId.put(mcpComponentId, List.copyOf(requiredRoles));
            }

            return new RequiredRolesChangeDTO(mcpComponentId, previousRoles, requiredRoles);
        }
    }

    @Import(PromotionIntTestConfiguration.class)
    static class SharedPromotionIntTestConfiguration {
    }
}

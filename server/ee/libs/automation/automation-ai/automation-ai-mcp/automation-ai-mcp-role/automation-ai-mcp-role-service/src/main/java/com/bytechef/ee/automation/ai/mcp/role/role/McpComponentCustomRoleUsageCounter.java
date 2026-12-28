/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.role;

import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.configuration.role.CustomRoleUsageCounter;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class McpComponentCustomRoleUsageCounter implements CustomRoleUsageCounter {

    private final McpComponentRoleService mcpComponentRoleService;

    @SuppressFBWarnings("EI")
    public McpComponentCustomRoleUsageCounter(McpComponentRoleService mcpComponentRoleService) {
        this.mcpComponentRoleService = mcpComponentRoleService;
    }

    @Override
    public long countByCustomRoleId(long customRoleId) {
        return mcpComponentRoleService.countByCustomRoleId(customRoleId);
    }

    @Override
    public String getUsageName() {
        return "MCP server components";
    }
}

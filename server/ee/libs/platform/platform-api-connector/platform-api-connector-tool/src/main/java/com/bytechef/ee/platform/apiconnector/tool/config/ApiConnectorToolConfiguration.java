/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.ApiConnectorToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class ApiConnectorToolConfiguration {

    @Bean
    @ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
    McpServerToolCallbackContributor apiConnectorMcpContributor(
        ApiConnectorToolCallbacksFactory apiConnectorToolCallbacksFactory) {

        return apiConnectorToolCallbacksFactory::writeToolCallbacks;
    }

    @Bean
    ApiConnectorToolCallbacksFactory apiConnectorToolCallbacksFactory(ApiConnectorFacade apiConnectorFacade) {
        return new ApiConnectorToolCallbacksFactory(apiConnectorFacade);
    }
}

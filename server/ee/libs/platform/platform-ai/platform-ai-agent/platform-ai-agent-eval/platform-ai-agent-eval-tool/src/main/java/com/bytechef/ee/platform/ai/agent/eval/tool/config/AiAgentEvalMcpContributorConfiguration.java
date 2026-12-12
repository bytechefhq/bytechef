/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class AiAgentEvalMcpContributorConfiguration {

    @Bean
    McpServerToolCallbackContributor aiAgentEvalMcpContributor(
        ObjectProvider<AiAgentEvalToolCallbacksFactory> aiAgentEvalToolCallbacksFactoryProvider) {

        return () -> {
            AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory =
                aiAgentEvalToolCallbacksFactoryProvider.getIfAvailable();

            return aiAgentEvalToolCallbacksFactory == null
                ? List.of() : aiAgentEvalToolCallbacksFactory.writeToolCallbacks();
        };
    }
}

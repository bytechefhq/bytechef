/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool.config;

import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoConfiguration
@ConditionalOnEEVersion
public class AiAgentEvalToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean(AiAgentEvalFacade.class)
    AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory(AiAgentEvalFacade aiAgentEvalFacade) {
        return new AiAgentEvalToolCallbacksFactory(aiAgentEvalFacade);
    }
}

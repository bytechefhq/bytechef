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

package com.bytechef.ai.copilot.config;

import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import com.bytechef.ai.tool.rule.BuildingRuleToolCallbacks;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class CopilotBuildingRuleConfiguration {

    @Bean
    static BeanPostProcessor copilotBuildingRuleBeanPostProcessor(
        ObjectProvider<BuildingRulePromptProvider> buildingRulePromptProviderProvider,
        ObjectProvider<BuildingRuleToolCallbacks> buildingRuleToolCallbacksProvider) {

        return new BeanPostProcessor() {

            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof CopilotSpringAIAgent copilotSpringAIAgent) {
                    copilotSpringAIAgent.setBuildingRulePromptProvider(
                        buildingRulePromptProviderProvider.getIfAvailable());
                    copilotSpringAIAgent.setBuildingRuleToolCallbacks(
                        buildingRuleToolCallbacksProvider.getIfAvailable());
                }

                return bean;
            }
        };
    }
}

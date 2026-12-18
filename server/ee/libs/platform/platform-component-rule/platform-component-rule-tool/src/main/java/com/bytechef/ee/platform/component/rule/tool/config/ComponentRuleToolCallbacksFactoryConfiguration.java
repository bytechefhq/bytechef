/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.config;

import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleToolCallbacksFactory;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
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
public class ComponentRuleToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean(ComponentRuleFacade.class)
    ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory(
        ComponentRuleFacade componentRuleFacade, ComponentDefinitionService componentDefinitionService,
        ClusterElementDefinitionService clusterElementDefinitionService, Evaluator evaluator) {

        return new ComponentRuleToolCallbacksFactory(
            componentRuleFacade, componentDefinitionService, clusterElementDefinitionService, evaluator);
    }
}

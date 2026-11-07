/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.config;

import com.bytechef.cache.LocalCaches;
import com.bytechef.ee.platform.component.rule.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsServiceImpl;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.time.Duration;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
class ComponentRuleCacheConfiguration {

    private static final Duration TIME_TO_LIVE = Duration.ofSeconds(10);

    @Bean
    LocalCaches componentRuleLocalCaches() {
        return new LocalCaches(
            Map.of(
                ComponentRuleService.ENABLED_COMPONENT_RULES_CACHE, TIME_TO_LIVE,
                ComponentRuleSettingsServiceImpl.SETTINGS_CACHE, TIME_TO_LIVE));
    }
}

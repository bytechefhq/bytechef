/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.cache.LocalCaches;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.ee.platform.component.rule.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.ComponentRuleSettingsService;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleServiceImpl;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsServiceImpl;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ComponentRuleCacheConfigurationTest {

    private final ComponentRuleRepository componentRuleRepository = mock(ComponentRuleRepository.class);
    private final PropertyService propertyService = mock(PropertyService.class);

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withPropertyValues("bytechef.edition=ee")
        .withUserConfiguration(CacheConfiguration.class, ComponentRuleCacheConfiguration.class)
        .withBean(ComponentRuleRepository.class, () -> componentRuleRepository)
        .withBean(Evaluator.class, () -> SpelEvaluator.builder()
            .build())
        .withBean(PropertyService.class, () -> propertyService)
        .withBean(ComponentRuleServiceImpl.class)
        .withBean(ComponentRuleSettingsServiceImpl.class);

    @BeforeEach
    void beforeEach() {
        when(componentRuleRepository.findAllEnabledForWorkspace("slack", null)).thenReturn(List.of());
        when(componentRuleRepository.findAllEnabledForWorkspace("slack", 42L)).thenReturn(List.of());
        when(propertyService.fetchProperty(ComponentRuleSettings.PROPERTY_KEY, Scope.PLATFORM, null))
            .thenReturn(Optional.empty());
    }

    @Test
    void testEnabledRulesAreFetchedOncePerTenantComponentAndWorkspace() {
        contextRunner.run(context -> {
            ComponentRuleService componentRuleService = context.getBean(ComponentRuleService.class);

            TenantContext.runWithTenantId("tenant_a", () -> {
                componentRuleService.getEnabledComponentRules("slack", null);
                componentRuleService.getEnabledComponentRules("slack", null);
                componentRuleService.getEnabledComponentRules("slack", 42L);
            });

            TenantContext.runWithTenantId(
                "tenant_b", () -> componentRuleService.getEnabledComponentRules("slack", null));

            verify(componentRuleRepository, times(2)).findAllEnabledForWorkspace("slack", null);
            verify(componentRuleRepository, times(1)).findAllEnabledForWorkspace("slack", 42L);
        });
    }

    @Test
    void testDeletingARuleEvictsTheEnabledRules() {
        contextRunner.run(context -> {
            ComponentRuleService componentRuleService = context.getBean(ComponentRuleService.class);

            componentRuleService.getEnabledComponentRules("slack", null);
            componentRuleService.deleteComponentRule(1L);
            componentRuleService.getEnabledComponentRules("slack", null);

            verify(componentRuleRepository, times(2)).findAllEnabledForWorkspace("slack", null);
        });
    }

    @Test
    void testSettingsAreCachedUntilTheyAreSaved() {
        contextRunner.run(context -> {
            ComponentRuleSettingsService componentRuleSettingsService = context.getBean(
                ComponentRuleSettingsService.class);

            componentRuleSettingsService.getSettings(null);
            componentRuleSettingsService.getSettings(null);

            verify(propertyService, times(1)).fetchProperty(ComponentRuleSettings.PROPERTY_KEY, Scope.PLATFORM, null);

            componentRuleSettingsService.saveSettings(ComponentRuleSettings.DEFAULT, null);
            componentRuleSettingsService.getSettings(null);

            verify(propertyService, times(2)).fetchProperty(ComponentRuleSettings.PROPERTY_KEY, Scope.PLATFORM, null);
        });
    }

    @Test
    void testBothCachesExpireAfterTenSeconds() {
        contextRunner.run(context -> {
            LocalCaches localCaches = context.getBean(LocalCaches.class);

            assertThat(localCaches.timeToLives())
                .containsEntry(ComponentRuleService.ENABLED_COMPONENT_RULES_CACHE, Duration.ofSeconds(10))
                .containsEntry(ComponentRuleSettingsServiceImpl.SETTINGS_CACHE, Duration.ofSeconds(10));
        });
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ComponentRuleIntTestConfiguration.class, properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
public class ComponentRuleSettingsServiceIntTest {

    private static final String PROPERTY_KEY = ComponentRuleSettings.PROPERTY_KEY;
    private static final long WORKSPACE_ID = 42L;

    @Autowired
    private ComponentRuleSettingsService componentRuleSettingsService;

    @Autowired
    private PropertyRepository propertyRepository;

    @MockitoSpyBean
    private PropertyService propertyService;

    @AfterEach
    public void afterEach() {
        propertyRepository.deleteAll();
    }

    @Test
    public void testAWorkspaceOverrideWinsOverTheTenantDefault() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(false, 12), null);
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 24), WORKSPACE_ID);

        assertThat(componentRuleSettingsService.getSettings(WORKSPACE_ID))
            .isEqualTo(new ComponentRuleSettings(true, 24));
    }

    @Test
    public void testAbsentAnOverrideTheTenantDefaultApplies() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 12), null);

        assertThat(componentRuleSettingsService.getSettings(WORKSPACE_ID))
            .isEqualTo(new ComponentRuleSettings(true, 12));
        assertThat(componentRuleSettingsService.getSettings(null)).isEqualTo(new ComponentRuleSettings(true, 12));
    }

    @Test
    public void testAbsentBothTheDocumentedDefaultApplies() {
        assertThat(componentRuleSettingsService.getSettings(WORKSPACE_ID)).isEqualTo(ComponentRuleSettings.DEFAULT);
        assertThat(componentRuleSettingsService.getSettings(null)).isEqualTo(ComponentRuleSettings.DEFAULT);
    }

    @Test
    public void testAWorkspaceOverrideDoesNotLeakIntoTheTenantDefault() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 24), WORKSPACE_ID);

        assertThat(componentRuleSettingsService.getSettings(null)).isEqualTo(ComponentRuleSettings.DEFAULT);
        assertThat(componentRuleSettingsService.getSettings(99L)).isEqualTo(ComponentRuleSettings.DEFAULT);
    }

    @Test
    public void testAStoredMapMissingAKeyFallsBackToTheDefaultForThatKey() {
        propertyService.save(PROPERTY_KEY, Map.of("observeMode", true), Scope.PLATFORM, null);

        assertThat(componentRuleSettingsService.getSettings(null))
            .isEqualTo(new ComponentRuleSettings(true, ComponentRuleSettings.DEFAULT.approvalExpiresInHours()));
    }

    @Test
    public void testAStoredValueOfTheWrongTypeFallsBackToTheDefault() {
        propertyService.save(
            PROPERTY_KEY, Map.of("observeMode", "yes", "approvalExpiresInHours", "twenty-four"), Scope.PLATFORM, null);

        assertThat(componentRuleSettingsService.getSettings(null)).isEqualTo(ComponentRuleSettings.DEFAULT);
    }

    @Test
    public void testGetSettingsFallsBackToTheDefaultWhenThePropertyServiceThrows() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 24), WORKSPACE_ID);

        doThrow(new UnsupportedOperationException())
            .when(propertyService)
            .fetchProperty(eq(PROPERTY_KEY), any(), any());

        assertThat(componentRuleSettingsService.getSettings(WORKSPACE_ID)).isEqualTo(ComponentRuleSettings.DEFAULT);
    }

    @Test
    public void testFetchWorkspaceOverrideReturnsOnlyTheWorkspacesOwnRow() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 12), null);

        assertThat(componentRuleSettingsService.fetchWorkspaceOverride(WORKSPACE_ID)).isEmpty();

        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 24), WORKSPACE_ID);

        assertThat(componentRuleSettingsService.fetchWorkspaceOverride(WORKSPACE_ID))
            .contains(new ComponentRuleSettings(true, 24));
    }

    @Test
    public void testFetchWorkspaceOverrideIsEmptyForANullWorkspace() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 12), null);

        assertThat(componentRuleSettingsService.fetchWorkspaceOverride(null)).isEmpty();
    }

    @Test
    public void testFetchWorkspaceOverrideDegradesToEmptyWhenThePropertyServiceThrows() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 24), WORKSPACE_ID);

        doThrow(new UnsupportedOperationException())
            .when(propertyService)
            .fetchProperty(PROPERTY_KEY, Scope.WORKSPACE, WORKSPACE_ID);

        assertThat(componentRuleSettingsService.fetchWorkspaceOverride(WORKSPACE_ID)).isEmpty();
    }

    @Test
    public void testSavingAWorkspaceOverrideWritesAWorkspaceScopedRow() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 12), WORKSPACE_ID);

        assertThat(fetchValue(Scope.WORKSPACE, WORKSPACE_ID))
            .containsEntry("observeMode", true)
            .containsEntry("approvalExpiresInHours", 12);
        assertThat(propertyService.fetchProperty(PROPERTY_KEY, Scope.PLATFORM, null)).isEmpty();
    }

    @Test
    public void testSavingTheTenantDefaultWritesAPlatformScopedRow() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(false, 1), null);

        assertThat(fetchValue(Scope.PLATFORM, null))
            .containsEntry("observeMode", false)
            .containsEntry("approvalExpiresInHours", 1);
    }

    @Test
    public void testSavingAnApprovalExpiryBelowOneHourIsRejected() {
        assertThatThrownBy(
            () -> componentRuleSettingsService.saveSettings(new ComponentRuleSettings(false, 0), WORKSPACE_ID))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("approvalExpiresInHours must be between 1 and");
        assertThatThrownBy(() -> componentRuleSettingsService.saveSettings(new ComponentRuleSettings(false, -5), null))
            .isInstanceOf(ConfigurationException.class);

        assertThat(propertyRepository.count()).isZero();
    }

    @Test
    public void testSavingAnApprovalExpiryAboveTheMaximumIsRejected() {
        int maxApprovalExpiresInHours = ComponentRuleSettings.MAX_APPROVAL_EXPIRES_IN_HOURS;

        assertThatThrownBy(
            () -> componentRuleSettingsService.saveSettings(
                new ComponentRuleSettings(false, maxApprovalExpiresInHours + 1), WORKSPACE_ID))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("between 1 and " + maxApprovalExpiresInHours);

        assertThat(propertyRepository.count()).isZero();

        componentRuleSettingsService.saveSettings(
            new ComponentRuleSettings(false, maxApprovalExpiresInHours), WORKSPACE_ID);

        assertThat(fetchValue(Scope.WORKSPACE, WORKSPACE_ID))
            .containsEntry("approvalExpiresInHours", maxApprovalExpiresInHours);
    }

    @Test
    public void testDeletingAWorkspaceOverrideFallsBackToTheTenantDefault() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(false, 48), null);
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 12), WORKSPACE_ID);

        assertThat(componentRuleSettingsService.getSettings(WORKSPACE_ID))
            .isEqualTo(new ComponentRuleSettings(true, 12));

        componentRuleSettingsService.deleteWorkspaceOverride(WORKSPACE_ID);

        assertThat(componentRuleSettingsService.getSettings(WORKSPACE_ID))
            .isEqualTo(new ComponentRuleSettings(false, 48));
        assertThat(componentRuleSettingsService.fetchWorkspaceOverride(WORKSPACE_ID)).isEmpty();
        assertThat(propertyService.fetchProperty(PROPERTY_KEY, Scope.PLATFORM, null)).isPresent();
    }

    @Test
    public void testDeletingAMissingWorkspaceOverrideChangesNothing() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(false, 48), null);

        componentRuleSettingsService.deleteWorkspaceOverride(WORKSPACE_ID);

        assertThat(componentRuleSettingsService.getSettings(WORKSPACE_ID))
            .isEqualTo(new ComponentRuleSettings(false, 48));
        assertThat(propertyRepository.count()).isEqualTo(1);
    }

    private Map<String, Object> fetchValue(Scope scope, @Nullable Long scopeId) {
        Optional<Property> propertyOptional = propertyService.fetchProperty(PROPERTY_KEY, scope, scopeId);

        assertThat(propertyOptional).isPresent();

        Property property = propertyOptional.get();

        return new HashMap<>(property.getValue());
    }
}

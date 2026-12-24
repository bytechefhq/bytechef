/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent.Language;
import com.bytechef.ee.platform.customcomponent.configuration.exception.CustomComponentErrorType;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.platform.customcomponent.file.storage.CustomComponentFileStorage;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentFacadeCreateEmptyTest {

    @Test
    void testCreateEmptyCustomComponentLoadsTemplateAndPersistsForJavascript() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        when(customComponentService.fetchCustomComponent("acme", 1))
            .thenReturn(Optional.empty());
        when(customComponentService.create(any()))
            .thenAnswer(invocation -> invocation.getArgument(0));

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        when(customComponentFileStorage.storeCustomComponentFile(anyString(), any()))
            .thenReturn(new FileEntry("acme_1.js", "file:///acme_1.js"));

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        CustomComponent customComponent = customComponentFacade.createEmptyCustomComponent(
            "acme", Language.JAVASCRIPT);

        ArgumentCaptor<CustomComponent> customComponentCaptor = ArgumentCaptor.forClass(CustomComponent.class);

        verify(customComponentService).create(customComponentCaptor.capture());

        CustomComponent createdCustomComponent = customComponentCaptor.getValue();

        assertThat(createdCustomComponent.getName()).isEqualTo("acme");
        assertThat(createdCustomComponent.getLanguage()).isEqualTo(Language.JAVASCRIPT);
        assertThat(createdCustomComponent.getTitle()).isEqualTo("acme");
        assertThat(createdCustomComponent.getComponentVersion()).isEqualTo(1);
        assertThat(customComponent.getName()).isEqualTo("acme");
    }

    @Test
    void testCreateEmptyCustomComponentStartsAsDraft() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        when(customComponentService.fetchCustomComponent("acme", 1))
            .thenReturn(Optional.empty());
        when(customComponentService.create(any()))
            .thenAnswer(invocation -> invocation.getArgument(0));

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        when(customComponentFileStorage.storeCustomComponentFile(anyString(), any()))
            .thenReturn(new FileEntry("acme_1.js", "file:///acme_1.js"));

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        customComponentFacade.createEmptyCustomComponent("acme", Language.JAVASCRIPT);

        ArgumentCaptor<CustomComponent> customComponentCaptor = ArgumentCaptor.forClass(CustomComponent.class);

        verify(customComponentService).create(customComponentCaptor.capture());

        CustomComponent createdCustomComponent = customComponentCaptor.getValue();

        assertThat(createdCustomComponent.getStatus()).isEqualTo(CustomComponent.Status.DRAFT);
        assertThat(createdCustomComponent.getPublishedDate()).isNull();
    }

    // Starting the Python engine alone can take longer than the default 30 seconds on a busy CI runner.
    @Timeout(120)
    @ParameterizedTest
    @EnumSource(value = Language.class, names = {
        "JAVASCRIPT", "PYTHON"
    })
    void testCreateEmptyCustomComponentStoresTheStarterOfTheLanguage(Language language) {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        when(customComponentService.create(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        String filename = "acme_1." + language.getExtension();

        when(customComponentFileStorage.storeCustomComponentFile(anyString(), any()))
            .thenReturn(new FileEntry(filename, "file:///" + filename));

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        CustomComponent customComponent = customComponentFacade.createEmptyCustomComponent("acme", language);

        assertThat(customComponent.getName()).isEqualTo("acme");
        assertThat(customComponent.getTitle()).isEqualTo("acme");
        assertThat(customComponent.getDescription()).isEqualTo("A custom component.");
        assertThat(customComponent.getComponentVersion()).isEqualTo(1);
        assertThat(customComponent.getLanguage()).isEqualTo(language);
        assertThat(customComponent.getStatus()).isEqualTo(CustomComponent.Status.DRAFT);

        verify(customComponentFileStorage).storeCustomComponentFile(eq(filename), any());
    }

    @ParameterizedTest
    @EnumSource(value = Language.class, names = {
        "JAVASCRIPT", "PYTHON"
    }, mode = EnumSource.Mode.EXCLUDE)
    void testCreateEmptyCustomComponentRejectsLanguagesWithoutAStarter(Language language) {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.createEmptyCustomComponent("acme", language))
            .isInstanceOf(ConfigurationException.class);

        verify(customComponentService, never()).create(any());
    }

    @Test
    void testCreateEmptyCustomComponentRejectsDuplicateName() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        when(customComponentService.fetchLatestCustomComponent("acme"))
            .thenReturn(Optional.of(new CustomComponent()));

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.createEmptyCustomComponent("acme", Language.JAVASCRIPT))
            .isInstanceOf(ConfigurationException.class);

        verify(customComponentService, never()).create(any());
        verify(customComponentFileStorage, never()).storeCustomComponentFile(anyString(), any());
    }

    @Test
    void testCreateEmptyCustomComponentRejectsNameOwnedByAnyVersion() {
        CustomComponent draftCustomComponent = new CustomComponent();

        draftCustomComponent.setName("acme");
        draftCustomComponent.setComponentVersion(2);
        draftCustomComponent.setStatus(CustomComponent.Status.DRAFT);

        CustomComponentService customComponentService = mock(CustomComponentService.class);

        when(customComponentService.fetchCustomComponent("acme", 1)).thenReturn(Optional.empty());
        when(customComponentService.fetchLatestCustomComponent("acme")).thenReturn(Optional.of(draftCustomComponent));

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.createEmptyCustomComponent("acme", Language.JAVASCRIPT))
            .isInstanceOf(ConfigurationException.class)
            .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
            .isEqualTo(CustomComponentErrorType.COMPONENT_ALREADY_EXISTS.getErrorKey());

        verify(customComponentService, never()).create(any());
        verify(customComponentFileStorage, never()).storeCustomComponentFile(anyString(), any());
    }

    @Test
    void testCreateEmptyCustomComponentRejectsNameContainingQuote() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        assertThatThrownBy(
            () -> customComponentFacade.createEmptyCustomComponent("acme\"; alert(1); //", Language.JAVASCRIPT))
                .isExactlyInstanceOf(ConfigurationException.class)
                .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(CustomComponentErrorType.INVALID_COMPONENT_NAME.getErrorKey());

        verify(customComponentService, never()).create(any());
        verify(customComponentFileStorage, never()).storeCustomComponentFile(anyString(), any());
    }

    @Test
    void testCreateEmptyCustomComponentRejectsBlankName() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.createEmptyCustomComponent("   ", Language.JAVASCRIPT))
            .isInstanceOf(ConfigurationException.class)
            .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
            .isEqualTo(CustomComponentErrorType.INVALID_COMPONENT_NAME.getErrorKey());

        verify(customComponentService, never()).create(any());
        verify(customComponentFileStorage, never()).storeCustomComponentFile(anyString(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "acme-tasks", "acme_tasks", "1acme", "acme tasks", "acmé"
    })
    void testCreateEmptyCustomComponentRejectsNameThatIsNotLettersAndDigits(String name) {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.createEmptyCustomComponent(name, Language.JAVASCRIPT))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("only letters and digits")
            .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
            .isEqualTo(CustomComponentErrorType.INVALID_COMPONENT_NAME.getErrorKey());

        verify(customComponentService, never()).create(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testCreateEmptyCustomComponentRejectsBuiltInComponentName() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);

        when(customComponentService.fetchCustomComponent("slack", 1)).thenReturn(Optional.empty());
        when(customComponentService.fetchLatestCustomComponent("slack")).thenReturn(Optional.empty());

        ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

        when(componentDefinitionService.hasComponentDefinition("slack", null)).thenReturn(true);

        ObjectProvider<ComponentDefinitionService> componentDefinitionServiceProvider = mock(ObjectProvider.class);

        when(componentDefinitionServiceProvider.getIfAvailable()).thenReturn(componentDefinitionService);

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(true), customComponentService,
            customComponentFileStorage, componentDefinitionServiceProvider);

        assertThatThrownBy(() -> customComponentFacade.createEmptyCustomComponent("slack", Language.JAVASCRIPT))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("built-in component")
            .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
            .isEqualTo(CustomComponentErrorType.INVALID_COMPONENT_NAME.getErrorKey());

        verify(customComponentService, never()).create(any());
        verify(customComponentFileStorage, never()).storeCustomComponentFile(anyString(), any());
    }

    private static ApplicationProperties applicationProperties(boolean javaEnabled) {
        ApplicationProperties.Component component = new ApplicationProperties.Component();

        ApplicationProperties.Component.CustomComponent customComponent = component.getCustomComponent();

        ApplicationProperties.Component.CustomComponent.Java java = customComponent.getJava();

        java.setEnabled(javaEnabled);

        ApplicationProperties applicationProperties = mock(ApplicationProperties.class);

        when(applicationProperties.getComponent()).thenReturn(component);

        return applicationProperties;
    }
}

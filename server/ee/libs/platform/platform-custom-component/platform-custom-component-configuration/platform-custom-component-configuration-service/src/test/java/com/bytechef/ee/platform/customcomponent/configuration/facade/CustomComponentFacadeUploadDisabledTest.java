/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent.Language;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.platform.customcomponent.file.storage.CustomComponentFileStorage;
import com.bytechef.exception.ConfigurationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentFacadeUploadDisabledTest {

    @Test
    void testSaveRejectsJavaUploadWhenJavaDisabled() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);
        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(false), customComponentService, customComponentFileStorage,
            mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.save(new byte[0], Language.JAVA))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(thrown -> {
                ConfigurationException configurationException = (ConfigurationException) thrown;

                assertThat(configurationException.getErrorKey()).isEqualTo(100);
                assertThat(configurationException.getEntityClass()).isEqualTo(CustomComponent.class);
            });

        verifyNoInteractions(customComponentService, customComponentFileStorage);
    }

    @Test
    void testSaveDoesNotGateNonJavaUploadWhenJavaDisabled() {
        CustomComponentService customComponentService = mock(CustomComponentService.class);
        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(false), customComponentService, customComponentFileStorage,
            mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.save(new byte[0], Language.JAVASCRIPT))
            .isNotInstanceOf(ConfigurationException.class);
    }

    @Test
    void testGetCustomComponentDefinitionRejectsStoredJavaComponentWhenJavaDisabled() {
        CustomComponent customComponent = new CustomComponent();

        customComponent.setLanguage(Language.JAVA);
        customComponent.setName("stored");

        CustomComponentService customComponentService = mock(CustomComponentService.class);

        when(customComponentService.getCustomComponent(1L)).thenReturn(customComponent);

        CustomComponentFileStorage customComponentFileStorage = mock(CustomComponentFileStorage.class);

        CustomComponentFacadeImpl customComponentFacade = new CustomComponentFacadeImpl(
            applicationProperties(false), customComponentService, customComponentFileStorage,
            mock(ObjectProvider.class));

        assertThatThrownBy(() -> customComponentFacade.getCustomComponentDefinition(1L))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(thrown -> {
                ConfigurationException configurationException = (ConfigurationException) thrown;

                assertThat(configurationException.getErrorKey()).isEqualTo(111);
            });

        verifyNoInteractions(customComponentFileStorage);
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

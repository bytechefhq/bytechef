/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.platform.customcomponent.file.storage.CustomComponentFileStorage;
import com.bytechef.ee.platform.customcomponent.loader.ComponentHandlerLoader;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;

/**
 * @version ee
 *
 * @author Claude Fable 5
 */
@ExtendWith(MockitoExtension.class)
class CustomComponentDynamicComponentHandlerRegistryTest {

    @Mock
    private CacheManager cacheManager;

    @Mock
    private CustomComponentFileStorage customComponentFileStorage;

    @Mock
    private CustomComponentService customComponentService;

    private CustomComponentDynamicComponentHandlerRegistry registry;

    @BeforeEach
    void setUp() {
        registry = createRegistry(false);
    }

    @Test
    void testGetComponentHandlersExcludesDrafts() {
        CustomComponent draft = new CustomComponent();

        draft.setEnabled(true);
        draft.setName("test");
        draft.setStatus(CustomComponent.Status.DRAFT);

        when(customComponentService.getCustomComponents()).thenReturn(List.of(draft));

        assertThat(registry.getComponentHandlers()).isEmpty();
    }

    @Test
    void testGetComponentHandlersExcludesDisabled() {
        CustomComponent disabled = new CustomComponent();

        disabled.setEnabled(false);
        disabled.setName("test");
        disabled.setStatus(CustomComponent.Status.PUBLISHED);

        when(customComponentService.getCustomComponents()).thenReturn(List.of(disabled));

        assertThat(registry.getComponentHandlers()).isEmpty();
    }

    @Test
    void testGetComponentHandlersSkipsAComponentThatFailsToLoad() {
        CustomComponent unloadable = publishedCustomComponent("unloadable", 1, CustomComponent.Language.PYTHON);
        CustomComponent loadable = publishedCustomComponent("loadable", 7, CustomComponent.Language.JAVASCRIPT);

        when(customComponentService.getCustomComponents()).thenReturn(List.of(unloadable, loadable));

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn("loadable");

        ComponentHandler componentHandler = mock(ComponentHandler.class);

        when(componentHandler.getDefinition()).thenReturn(componentDefinition);

        try (MockedStatic<ComponentHandlerLoader> componentHandlerLoader = mockStatic(ComponentHandlerLoader.class)) {
            componentHandlerLoader
                .when(() -> ComponentHandlerLoader.loadComponentHandler(
                    any(), eq(CustomComponent.Language.PYTHON), any(), any()))
                .thenThrow(new RuntimeException("language 'python' is not installed"));
            componentHandlerLoader
                .when(() -> ComponentHandlerLoader.loadComponentHandler(
                    any(), eq(CustomComponent.Language.JAVASCRIPT), any(), any()))
                .thenReturn(componentHandler);

            List<? extends ComponentHandler> componentHandlers = registry.getComponentHandlers();

            assertThat(componentHandlers).hasSize(1);

            ComponentDefinition survivingDefinition = componentHandlers.get(0)
                .getDefinition();

            assertThat(survivingDefinition.getName()).isEqualTo("loadable");
            assertThat(survivingDefinition.getVersion()).isEqualTo(7);
        }
    }

    @Test
    void testFetchComponentHandlerExcludesDraft() {
        CustomComponent draft = new CustomComponent();

        draft.setName("test");
        draft.setStatus(CustomComponent.Status.DRAFT);

        when(customComponentService.fetchCustomComponent("test", 2)).thenReturn(Optional.of(draft));

        assertThat(registry.fetchComponentHandler("test", 2)).isEmpty();
    }

    @Test
    void testGetComponentHandlersExcludesStoredJavaComponentWhenJavaDisabled() {
        CustomComponent customComponent = publishedCustomComponent("stored", 1, CustomComponent.Language.JAVA);

        when(customComponentService.getCustomComponents()).thenReturn(List.of(customComponent));

        try (MockedStatic<ComponentHandlerLoader> componentHandlerLoader = mockStatic(ComponentHandlerLoader.class)) {
            assertThat(registry.getComponentHandlers()).isEmpty();
            assertThat(registry.getComponentHandlers("stored")).isEmpty();

            componentHandlerLoader.verifyNoInteractions();
        }
    }

    @Test
    void testFetchComponentHandlerExcludesStoredJavaComponentWhenJavaDisabled() {
        CustomComponent customComponent = publishedCustomComponent("stored", 1, CustomComponent.Language.JAVA);

        when(customComponentService.fetchCustomComponent("stored", 1)).thenReturn(Optional.of(customComponent));

        try (MockedStatic<ComponentHandlerLoader> componentHandlerLoader = mockStatic(ComponentHandlerLoader.class)) {
            assertThat(registry.fetchComponentHandler("stored", 1)).isEmpty();

            componentHandlerLoader.verifyNoInteractions();
        }
    }

    @Test
    void testStoredJavaComponentLoadsWhenJavaEnabled() {
        registry = createRegistry(true);

        CustomComponent customComponent = publishedCustomComponent("stored", 1, CustomComponent.Language.JAVA);

        when(customComponentService.getCustomComponents()).thenReturn(List.of(customComponent));
        when(customComponentService.fetchCustomComponent("stored", 1)).thenReturn(Optional.of(customComponent));

        ComponentHandler componentHandler = mock(ComponentHandler.class);

        when(componentHandler.getDefinition()).thenReturn(mock(ComponentDefinition.class));

        try (MockedStatic<ComponentHandlerLoader> componentHandlerLoader = mockStatic(ComponentHandlerLoader.class)) {
            componentHandlerLoader
                .when(() -> ComponentHandlerLoader.loadComponentHandler(
                    any(), eq(CustomComponent.Language.JAVA), any(), any()))
                .thenReturn(componentHandler);

            assertThat(registry.getComponentHandlers()).hasSize(1);
            assertThat(registry.fetchComponentHandler("stored", 1)).isPresent();
        }
    }

    private CustomComponentDynamicComponentHandlerRegistry createRegistry(boolean javaEnabled) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Component component = applicationProperties.getComponent();

        ApplicationProperties.Component.CustomComponent customComponent = component.getCustomComponent();

        ApplicationProperties.Component.CustomComponent.Java java = customComponent.getJava();

        java.setEnabled(javaEnabled);

        return new CustomComponentDynamicComponentHandlerRegistry(
            applicationProperties, cacheManager, customComponentFileStorage, customComponentService);
    }

    private static CustomComponent publishedCustomComponent(
        String name, int componentVersion, CustomComponent.Language language) {

        CustomComponent customComponent = new CustomComponent();

        customComponent.setComponentVersion(componentVersion);
        customComponent.setEnabled(true);
        customComponent.setLanguage(language);
        customComponent.setName(name);
        customComponent.setStatus(CustomComponent.Status.PUBLISHED);

        return customComponent;
    }
}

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
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent.Language;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.platform.customcomponent.file.storage.CustomComponentFileStorage;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringJUnitConfig(CustomComponentFacadeMethodSecurityTest.MethodSecurityTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
class CustomComponentFacadeMethodSecurityTest {

    private static final long CUSTOM_COMPONENT_ID = 42L;

    @Autowired
    private CustomComponentFacade customComponentFacade;

    @Autowired
    private CustomComponentFileStorage customComponentFileStorage;

    @Autowired
    private CustomComponentService customComponentService;

    private CustomComponent customComponent;

    @BeforeEach
    void beforeEach() {
        reset(customComponentFileStorage, customComponentService);

        FileEntry componentFileEntry = new FileEntry("example.js", "file:///example.js");

        customComponent = new CustomComponent();

        customComponent.setComponent(componentFileEntry);
        customComponent.setLanguage(Language.JAVASCRIPT);

        when(customComponentService.getCustomComponent(CUSTOM_COMPONENT_ID)).thenReturn(customComponent);
        when(customComponentService.getCustomComponents()).thenReturn(List.of(customComponent));
        when(customComponentService.publishCustomComponent(CUSTOM_COMPONENT_ID)).thenReturn(customComponent);
        when(customComponentFileStorage.readCustomComponentFileContent(componentFileEntry)).thenReturn("source");
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testNonAdminIsDeniedTheAdminOperations() {
        authenticate("ROLE_USER");

        assertDenied(() -> customComponentFacade.getCustomComponent(CUSTOM_COMPONENT_ID));
        assertDenied(() -> customComponentFacade.getCustomComponentSource(CUSTOM_COMPONENT_ID));
        assertDenied(() -> customComponentFacade.createEmptyCustomComponent("example", Language.JAVASCRIPT));
        assertDenied(() -> customComponentFacade.save(new byte[0], Language.JAVASCRIPT));
        assertDenied(() -> customComponentFacade.updateCustomComponentSource(CUSTOM_COMPONENT_ID, "source"));
        assertDenied(() -> customComponentFacade.publishCustomComponent(CUSTOM_COMPONENT_ID));
        assertDenied(() -> customComponentFacade.delete(CUSTOM_COMPONENT_ID));

        verifyNoInteractions(customComponentFileStorage, customComponentService);
    }

    @Test
    void testNonAdminListsTheCustomComponents() {
        authenticate("ROLE_USER");

        assertThat(customComponentFacade.getCustomComponents()).containsExactly(customComponent);
    }

    @Test
    void testAdminReadsACustomComponentAndItsSource() {
        authenticate("ROLE_ADMIN");

        assertThat(customComponentFacade.getCustomComponent(CUSTOM_COMPONENT_ID)).isSameAs(customComponent);
        assertThat(customComponentFacade.getCustomComponentSource(CUSTOM_COMPONENT_ID)).isEqualTo("source");
    }

    @Test
    void testAdminPublishesAndDeletesACustomComponent() {
        authenticate("ROLE_ADMIN");

        assertThat(customComponentFacade.publishCustomComponent(CUSTOM_COMPONENT_ID)).isSameAs(customComponent);

        customComponentFacade.delete(CUSTOM_COMPONENT_ID);

        verify(customComponentService).delete(CUSTOM_COMPONENT_ID);
    }

    private static void assertDenied(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable).isInstanceOf(AccessDeniedException.class);
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "password", authority));

        SecurityContextHolder.setContext(securityContext);
    }

    @Configuration
    @EnableMethodSecurity
    @Import(CustomComponentFacadeImpl.class)
    static class MethodSecurityTestConfiguration {

        @Bean
        ApplicationProperties applicationProperties() {
            return new ApplicationProperties();
        }

        @Bean
        CustomComponentFileStorage customComponentFileStorage() {
            return mock(CustomComponentFileStorage.class);
        }

        @Bean
        CustomComponentService customComponentService() {
            return mock(CustomComponentService.class);
        }
    }
}

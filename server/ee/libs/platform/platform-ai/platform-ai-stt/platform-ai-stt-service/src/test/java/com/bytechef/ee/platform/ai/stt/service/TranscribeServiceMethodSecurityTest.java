/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.stt.SttProvider;
import com.bytechef.ee.platform.ai.stt.SttProvider.TranscriptResult;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import com.bytechef.platform.security.web.expression.PlatformUserSecurity;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringJUnitConfig(TranscribeServiceMethodSecurityTest.MethodSecurityTestConfiguration.class)
@TestPropertySource(
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.edition=ee"
    })
class TranscribeServiceMethodSecurityTest {

    private static final int ENVIRONMENT_ID = 2;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiProviderFacade aiProviderFacade;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private SttProvider sttProvider;

    @Autowired
    private TranscribeService transcribeService;

    @BeforeEach
    void setUp() {
        reset(aiProviderFacade, permissionService, sttProvider);

        when(aiProviderFacade.getApiKey(Provider.OPEN_AI.getKey(), ENVIRONMENT_ID)).thenReturn("sk-test");
        when(sttProvider.getKey()).thenReturn("openai");
        when(sttProvider.transcribe(any())).thenReturn(new TranscriptResult("hello", 0L, null));

        authenticate(new TestingAuthenticationToken("user", "password", "ROLE_USER"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testTranscribeIsDeniedWithoutTheViewScope() {
        assertThatThrownBy(() -> transcribe())
            .isInstanceOf(AccessDeniedException.class);

        verify(sttProvider, never()).transcribe(any());
    }

    @Test
    void testTranscribeIsAllowedWithTheViewScope() {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "AI_HUB_VIEW")).thenReturn(true);

        TranscriptResult transcriptResult = transcribe();

        assertThat(transcriptResult.text()).isEqualTo("hello");
    }

    @Test
    void testRestrictedPrincipalCannotTranscribeEvenWithTheViewScope() {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "AI_HUB_VIEW")).thenReturn(true);

        RestrictedAuthentication restrictedAuthentication = mock(RestrictedAuthentication.class);

        when(restrictedAuthentication.isAuthenticated()).thenReturn(true);

        authenticate(restrictedAuthentication);

        assertThatThrownBy(() -> transcribe())
            .isInstanceOf(AccessDeniedException.class);

        verify(sttProvider, never()).transcribe(any());
    }

    private TranscriptResult transcribe() {
        return transcribeService.transcribe(WORKSPACE_ID, ENVIRONMENT_ID, new ByteArrayInputStream(new byte[] {
            1
        }), "audio/webm", null);
    }

    private static void authenticate(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    private interface RestrictedAuthentication extends Authentication, NonPlatformUserAuthentication {
    }

    @Configuration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import({
        PlatformUserSecurity.class, TranscribeServiceImpl.class
    })
    static class MethodSecurityTestConfiguration {

        @Bean
        AiProviderFacade aiProviderFacade() {
            return mock(AiProviderFacade.class);
        }

        @Bean
        ApplicationProperties applicationProperties() {
            ApplicationProperties applicationProperties = new ApplicationProperties();

            ApplicationProperties.Ai ai = applicationProperties.getAi();

            ai.getStt()
                .setProvider(ApplicationProperties.Ai.Stt.Provider.OPENAI);

            return applicationProperties;
        }

        @Bean
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }

        @Bean
        SttProvider sttProvider() {
            return mock(SttProvider.class);
        }
    }
}

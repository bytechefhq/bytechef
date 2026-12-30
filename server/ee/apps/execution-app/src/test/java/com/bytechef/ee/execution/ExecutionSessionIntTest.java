/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.saml2.provider.service.authentication.DefaultSaml2AuthenticatedPrincipal;
import org.springframework.security.saml2.provider.service.authentication.Saml2AssertionAuthentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2ResponseAssertion;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * @version ee
 */
@AutoConfigureMockMvc
@Import({
    PostgreSQLContainerConfiguration.class, RedisContainerConfiguration.class
})
@SpringBootTest(classes = ExecutionApplication.class)
class ExecutionSessionIntTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PermissionService permissionService;

    @Autowired
    private SessionRepository<? extends Session> sessionRepository;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(userService.isUserActivated("admin@localhost.com")).thenReturn(true);
    }

    @Test
    void testUnauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/platform/internal/jobs"))
            .andExpect(result -> assertThat(result.getResponse()
                .getStatus()).isEqualTo(401));
    }

    @Test
    void testSessionWrittenElsewhereIsAccepted() throws Exception {
        String sessionId = saveSession(sessionRepository, formLoginSecurityContext());

        mockMvc.perform(get("/api/platform/internal/jobs")
            .cookie(new Cookie("SESSION", EncodingUtils.base64EncodeToString(sessionId))))
            .andExpect(result -> assertThat(result.getResponse()
                .getStatus()).isEqualTo(200));
    }

    @Test
    void testSessionOfADeactivatedUserIsEnded() throws Exception {
        String sessionId = saveSession(sessionRepository, formLoginSecurityContext());

        when(userService.isUserActivated("admin@localhost.com")).thenReturn(false);

        mockMvc.perform(get("/api/platform/internal/jobs")
            .cookie(new Cookie("SESSION", EncodingUtils.base64EncodeToString(sessionId))))
            .andExpect(result -> assertThat(result.getResponse()
                .getStatus()).isEqualTo(401));

        assertThat(sessionRepository.findById(sessionId)).isNull();
    }

    @Test
    void testSamlSessionWrittenElsewhereIsAccepted() throws Exception {
        String sessionId = saveSession(sessionRepository, samlLoginSecurityContext());

        mockMvc.perform(get("/api/platform/internal/jobs")
            .cookie(new Cookie("SESSION", EncodingUtils.base64EncodeToString(sessionId))))
            .andExpect(result -> assertThat(result.getResponse()
                .getStatus()).isEqualTo(200));
    }

    @Test
    void testPublicFormsAreOpen() throws Exception {
        for (String path : List.of(
            "/api/automation/internal/trigger-form/abc", "/api/platform/internal/approval-form/abc")) {

            assertThat(anonymousStatus(get(path))).as(path)
                .isNotIn(401, 403);
        }
    }

    @Test
    void testApprovalFormTakesThePersonOfAFormLoginSession() throws Exception {
        stubActivatedAccount();

        String sessionId = saveSession(sessionRepository, formLoginSecurityContext());

        assertThat(approvalFormAnswerStatus(sessionId)).isNotIn(401, 403);
    }

    @Test
    void testApprovalFormDoesNotTakeThePersonOfASamlSession() throws Exception {
        stubActivatedAccount();

        String sessionId = saveSession(sessionRepository, samlLoginSecurityContext());

        assertThat(approvalFormAnswerStatus(sessionId)).isEqualTo(401);
    }

    @Test
    void testApprovalFormAnswerWithoutASessionIsRefused() throws Exception {
        assertThat(anonymousStatus(approvalFormAnswer())).isEqualTo(401);
    }

    private static MockHttpServletRequestBuilder approvalFormAnswer(Cookie... cookies) {
        Cookie[] requestCookies = Arrays.copyOf(cookies, cookies.length + 1);

        requestCookies[cookies.length] = new Cookie("XSRF-TOKEN", "csrf-token");

        return post("/api/platform/internal/approval-form/abc/responses")
            .cookie(requestCookies)
            .header("X-XSRF-TOKEN", "csrf-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"approved\": true}");
    }

    private int approvalFormAnswerStatus(String sessionId) throws Exception {
        return mockMvc.perform(
            approvalFormAnswer(new Cookie("SESSION", EncodingUtils.base64EncodeToString(sessionId))))
            .andReturn()
            .getResponse()
            .getStatus();
    }

    private void stubActivatedAccount() {
        User user = new User();

        user.setActivated(true);
        user.setEmail("admin@localhost.com");
        user.setLogin("admin@localhost.com");

        when(userService.fetchUserByLogin("admin@localhost.com")).thenReturn(Optional.of(user));
        when(userService.fetchUserByEmail("admin@localhost.com")).thenReturn(Optional.of(user));
    }

    private int anonymousStatus(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        try {
            return mockMvc.perform(requestBuilder)
                .andReturn()
                .getResponse()
                .getStatus();
        } catch (ServletException servletException) {
            return 500;
        }
    }

    private static SecurityContext formLoginSecurityContext() {
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));

        return new SecurityContextImpl(
            UsernamePasswordAuthenticationToken.authenticated(
                new org.springframework.security.core.userdetails.User(
                    "admin@localhost.com", "", authorities),
                null, authorities));
    }

    @SuppressWarnings("deprecation")
    private static SecurityContext samlLoginSecurityContext() {
        Saml2ResponseAssertion saml2ResponseAssertion = Saml2ResponseAssertion.withResponseValue("<saml2:Response/>")
            .nameId("admin@localhost.com")
            .attributes(Map.of("email", List.of("admin@localhost.com")))
            .build();

        return new SecurityContextImpl(
            new Saml2AssertionAuthentication(
                new DefaultSaml2AuthenticatedPrincipal("admin@localhost.com", saml2ResponseAssertion),
                saml2ResponseAssertion,
                List.of(
                    new SimpleGrantedAuthority("ROLE_ADMIN"),
                    FactorGrantedAuthority.fromAuthority(FactorGrantedAuthority.SAML_RESPONSE_AUTHORITY)),
                "saml-1"));
    }

    private static <S extends Session> String saveSession(
        SessionRepository<S> sessionRepository, SecurityContext securityContext) {

        S session = sessionRepository.createSession();

        session.setAttribute("SPRING_SECURITY_CONTEXT", securityContext);

        sessionRepository.save(session);

        return session.getId();
    }
}

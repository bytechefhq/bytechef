/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.security.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.security.web.config.AuthorizeHttpRequestContributor;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.config.SecurityConfiguration;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc
@EnableConfigurationProperties(ApplicationProperties.class)
@SpringBootTest(
    classes = {
        SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class,
        WebhookAuthorizeHttpRequestContributorIntTest.WebhookSecurityTestConfiguration.class
    },
    properties = {
        "bytechef.security.content-security-policy=default-src 'self'",
        "bytechef.security.remember-me.key=webhook-security-int-test"
    })
class WebhookAuthorizeHttpRequestContributorIntTest {

    @MockitoBean
    private AuthenticationFailureHandler authenticationFailureHandler;

    @MockitoBean
    private AuthenticationSuccessHandler authenticationSuccessHandler;

    @MockitoBean(name = "corsConfigurationSource")
    private CorsConfigurationSource corsConfigurationSource;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private RememberMeServices rememberMeServices;

    @MockitoBean
    private UserService userService;

    @ParameterizedTest
    @ValueSource(strings = {
        "/approval/short-token", "/discord/interactivity", "/mattermost/interactivity",
        "/microsoft-teams/interactivity", "/slack/interactivity", "/telegram/interactivity", "/whatsapp/interactivity"
    })
    void testUnauthenticatedPostWithoutCsrfTokenReachesTheController(String path) throws Exception {
        mockMvc.perform(
            post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(content().string("reached"));
    }

    @Test
    void testUnauthenticatedGetReachesTheClientMetadataDocument() throws Exception {
        mockMvc.perform(get("/client-metadata.json"))
            .andExpect(status().isOk())
            .andExpect(content().string("reached"));
    }

    @Test
    void testUnlistedPathIsStillDenied() throws Exception {
        mockMvc.perform(
            post("/slack/unlisted")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void testApprovalFormResponseWithoutCsrfTokenIsDenied() throws Exception {
        mockMvc.perform(postApprovalFormResponse())
            .andExpect(status().isForbidden())
            .andExpect(content().string(""));

        mockMvc.perform(postApprovalFormResponse().session(createSignedInSession()))
            .andExpect(status().isForbidden())
            .andExpect(content().string(""));
    }

    @Test
    void testApprovalFormResponseWithAWrongCsrfTokenIsDenied() throws Exception {
        mockMvc.perform(
            postApprovalFormResponse()
                .session(createSignedInSession())
                .cookie(new Cookie("XSRF-TOKEN", "token-1"))
                .header("X-XSRF-TOKEN", "token-2"))
            .andExpect(status().isForbidden())
            .andExpect(content().string(""));
    }

    @Test
    void testApprovalFormResponseWithTheCsrfTokenReachesTheController() throws Exception {
        when(userService.isUserActivated(any())).thenReturn(true);

        mockMvc.perform(
            postApprovalFormResponse()
                .session(createSignedInSession())
                .cookie(new Cookie("XSRF-TOKEN", "token-1"))
                .header("X-XSRF-TOKEN", "token-1"))
            .andExpect(status().isOk())
            .andExpect(content().string("reached"));
    }

    private static MockHttpSession createSignedInSession() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated("admin@localhost.com", null, List.of()));

        MockHttpSession session = new MockHttpSession();

        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

        return session;
    }

    private static MockHttpServletRequestBuilder postApprovalFormResponse() {
        return post("/api/platform/internal/approval-form/short-token/responses")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}");
    }

    @EnableWebSecurity
    @TestConfiguration
    static class WebhookSecurityTestConfiguration {

        @Bean
        List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
            return List.of(new WebhookAuthorizeHttpRequestContributor(), new ApprovalFormPermitAllContributor());
        }

        @Bean
        List<SecurityConfigurerContributor> securityConfigurerContributors() {
            return List.of();
        }

        @Bean
        List<SpaWebFilterContributor> spaWebFilterContributors() {
            return List.of(new WebhookSpaWebFilterContributor());
        }

        @RestController
        static class InteractivityController {

            @PostMapping({
                "/api/platform/internal/approval-form/short-token/responses", "/approval/short-token",
                "/discord/interactivity", "/mattermost/interactivity", "/microsoft-teams/interactivity",
                "/slack/interactivity", "/slack/unlisted", "/telegram/interactivity", "/whatsapp/interactivity"
            })
            String interactivity() {
                return "reached";
            }

            @GetMapping("/client-metadata.json")
            String clientMetadataDocument() {
                return "reached";
            }
        }

        private static class ApprovalFormPermitAllContributor implements AuthorizeHttpRequestContributor {

            @Override
            public List<String> getApiPermitAllRequestMatcherPaths() {
                return List.of("/api/platform/internal/approval-form/**");
            }
        }
    }
}

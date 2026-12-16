/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration.OVERRIDE;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.config.SecurityConfiguration;
import com.bytechef.static_resources.config.StaticResourcesWebConfiguration;
import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppViewerSecurityIntTest {

    private static final String VIEWER_POLICY = "default-src 'none'; frame-src 'none'; "
        + "script-src 'self' 'unsafe-inline'; worker-src blob:; style-src 'self' 'unsafe-inline'; "
        + "img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'; form-action 'none'; "
        + "base-uri 'none'; frame-ancestors 'self'";

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class,
            ByteChefAppViewerAuthorizeHttpRequestContributor.class, EnterpriseEdition.PageConfiguration.class
        },
        properties = {
            "bytechef.edition=ee", "bytechef.security.content-security-policy=default-src 'self'",
            "bytechef.security.remember-me.key=test"
        })
    class EnterpriseEdition {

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

        @Test
        void testViewerLoadsWithoutASessionAndHasOneCompletePolicy() throws Exception {
            MvcResult mvcResult = mockMvc.perform(get("/app-viewer.html?instance=7"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Frame-Options"))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getHeaders("Content-Security-Policy")).containsExactly(VIEWER_POLICY);
        }

        @ParameterizedTest
        @MethodSource("pathVariants")
        void testPathVariantsHaveTheirExpectedResult(String path, int status, boolean served) throws Exception {
            MvcResult mvcResult = mockMvc.perform(get(URI.create("http://localhost" + path)))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getStatus()).isEqualTo(status);

            if (served) {
                assertThat(response.getContentAsString()).contains("viewer stand-in");
                assertThat(response.getHeaders("Content-Security-Policy")).containsExactly(VIEWER_POLICY);
                assertThat(response.getHeader("X-Frame-Options")).isNull();

                return;
            }

            assertThat(response.getContentAsString()).doesNotContain("viewer stand-in");
            assertThat(response.getHeaders("Content-Security-Policy")).isEmpty();

            if (status == 200) {
                assertThat(response.getForwardedUrl()).isEqualTo("/index.html");
            }
        }

        static Stream<Arguments> pathVariants() {
            return Stream.of(
                Arguments.of("/app%2Dviewer.html", 200, true), Arguments.of("/%61pp-viewer.html", 200, true),
                Arguments.of("/app-viewer.html/", 200, false), Arguments.of("/app-viewer.html.", 200, false),
                Arguments.of("/app-viewer.html%20", 200, false), Arguments.of("/app-viewer.html%3Fx", 200, false),
                Arguments.of("/App-Viewer.html", 403, false), Arguments.of("/APP-VIEWER.HTML", 403, false),
                Arguments.of("/app-viewer.html;a=b", 400, false));
        }

        @Test
        void testIndexHtmlStillHasNoPolicy() throws Exception {
            mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
        }

        @Test
        void testCallsOfTheViewerNeedASignedInUser() throws Exception {
            mockMvc.perform(get("/api/automation/internal/app-probe"))
                .andExpect(status().isUnauthorized());
        }

        @EnableWebSecurity
        @TestConfiguration
        static class PageConfiguration {

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }

            @RestController
            static class PageController {

                @GetMapping("/api/automation/internal/app-probe")
                String appProbe() {
                    return "probe";
                }

                @GetMapping("/app-viewer.html")
                String appViewer() {
                    return "viewer stand-in";
                }

                @GetMapping("/index.html")
                String index() {
                    return "index";
                }
            }
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class,
            ByteChefAppViewerAuthorizeHttpRequestContributor.class, StaticPage.PageConfiguration.class
        },
        properties = {
            "bytechef.edition=ee", "bytechef.resources.web=classpath:/static-page/",
            "bytechef.security.content-security-policy=default-src 'self'", "bytechef.security.remember-me.key=test"
        })
    class StaticPage {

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

        @Test
        void testGetHeadAndNotModifiedAnswersHaveThePolicy() throws Exception {
            MockHttpServletResponse getResponse = perform(get("/app-viewer.html"), 200);

            assertThat(getResponse.getContentAsString()).contains("static viewer");

            MockHttpServletResponse headResponse = perform(head("/app-viewer.html"), 200);

            assertThat(headResponse.getContentAsString()).isEmpty();

            String lastModified = getResponse.getHeader("Last-Modified");

            assertThat(lastModified).isNotNull();

            MockHttpServletResponse notModifiedResponse = perform(
                get("/app-viewer.html").header("If-Modified-Since", lastModified), 304);

            assertThat(notModifiedResponse.getContentAsString()).isEmpty();
        }

        private MockHttpServletResponse perform(MockHttpServletRequestBuilder requestBuilder, int status)
            throws Exception {

            MvcResult mvcResult = mockMvc.perform(requestBuilder)
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getStatus()).isEqualTo(status);
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-cache");
            assertThat(response.getHeader("X-Frame-Options")).isNull();
            assertThat(response.getHeaders("Content-Security-Policy")).containsExactly(VIEWER_POLICY);

            return response;
        }

        @EnableWebMvc
        @EnableWebSecurity
        @TestConfiguration
        static class PageConfiguration {

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }

            @Bean
            StaticResourcesWebConfiguration staticResourcesWebConfiguration(
                ApplicationProperties applicationProperties) {

                return new StaticResourcesWebConfiguration(applicationProperties);
            }
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class,
            ByteChefAppViewerAuthorizeHttpRequestContributor.class, CommunityEdition.PageConfiguration.class
        },
        properties = {
            "bytechef.edition=ce", "bytechef.security.content-security-policy=default-src 'self'",
            "bytechef.security.remember-me.key=test"
        })
    class CommunityEdition {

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

        @Test
        void testViewerIsNotServedAndHasNoPolicy() throws Exception {
            mockMvc.perform(get("/app-viewer.html"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
        }

        @EnableWebSecurity
        @TestConfiguration
        static class PageConfiguration {

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }

            @RestController
            static class PageController {

                @GetMapping("/app-viewer.html")
                String appViewer() {
                    return "viewer stand-in";
                }
            }
        }
    }
}

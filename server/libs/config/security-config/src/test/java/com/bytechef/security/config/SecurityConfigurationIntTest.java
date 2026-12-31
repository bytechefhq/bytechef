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

package com.bytechef.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration.OVERRIDE;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.web.authentication.CredentialAuthenticationSuccessEvent;
import com.bytechef.platform.security.web.authentication.CredentialType;
import com.bytechef.platform.security.web.authentication.TenantWebAuthenticationDetails;
import com.bytechef.platform.security.web.config.AuthorizeHttpRequestContributor;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.platform.security.web.config.TwoFactorAuthenticationCustomizer;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.PersistentTokenService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TwoFactorAuthentication;
import com.bytechef.security.web.filter.TwoFactorVerificationFilter;
import com.bytechef.security.web.rememberme.PersistentTokenRememberMeServices;
import com.bytechef.tenant.service.TenantService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
import org.springframework.security.authentication.RememberMeAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AbstractAuthenticationEvent;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
class SecurityConfigurationIntTest {

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class,
            FrameAncestors.FrameAncestorsConfiguration.class
        })
    class FrameAncestors {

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
            "/automation-hub.html", "/integration-marketplace.html", "/workflow-builder.html"
        })
        void testFrameablePageRestrictsFrameAncestorsToConfiguredOrigins(String path) throws Exception {
            mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Frame-Options"))
                .andExpect(
                    header().string("Content-Security-Policy", "frame-ancestors https://a.example https://b.example"));
        }

        @Test
        void testIndexPageHasNoFrameAncestorsDirective() throws Exception {
            mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
        }

        @Test
        void testSignedInSessionIsNotLookedUpForAPage() throws Exception {
            mockMvc.perform(get("/index.html").session(createSession("jane", "ROLE_USER")))
                .andExpect(status().isOk());

            verifyNoInteractions(userService);
        }

        @TestConfiguration
        static class FrameAncestorsConfiguration {

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of(new AuthorizeHttpRequestContributor() {

                    @Override
                    public List<String> getFrameAncestors() {
                        return List.of("https://a.example", "https://b.example");
                    }

                    @Override
                    public List<String> getFrameablePermitAllRequestMatcherPaths() {
                        return List.of("/automation-hub.html", "/integration-marketplace.html",
                            "/workflow-builder.html");
                    }
                });
            }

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

                @GetMapping("/automation-hub.html")
                String automationHub() {
                    return "automation-hub";
                }

                @GetMapping("/index.html")
                String index() {
                    return "index";
                }

                @GetMapping("/integration-marketplace.html")
                String integrationMarketplace() {
                    return "integration-marketplace";
                }

                @GetMapping("/workflow-builder.html")
                String workflowBuilder() {
                    return "workflow-builder";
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
            FrameablePage.FrameablePageConfiguration.class
        })
    class FrameablePage {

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

        @ParameterizedTest
        @ValueSource(strings = {
            "/automation-hub.html", "/integration-marketplace.html", "/workflow-builder.html"
        })
        void testFrameablePageIsPermittedWithoutFrameOptions(String path) throws Exception {
            mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Frame-Options"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
        }

        @Test
        void testIndexPageKeepsFrameOptions() throws Exception {
            mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"));
        }

        @Test
        void testSpaRouteKeepsFrameOptions() throws Exception {
            mockMvc.perform(get("/automation/projects"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"));
        }

        @Test
        void testUnlistedPageIsDenied() throws Exception {
            mockMvc.perform(get("/other.html"))
                .andExpect(status().isForbidden());
        }

        @TestConfiguration
        static class FrameablePageConfiguration {

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of(new AuthorizeHttpRequestContributor() {

                    @Override
                    public List<String> getFrameablePermitAllRequestMatcherPaths() {
                        return List.of("/automation-hub.html", "/integration-marketplace.html",
                            "/workflow-builder.html");
                    }
                });
            }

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

                @GetMapping("/automation-hub.html")
                String automationHub() {
                    return "automation-hub";
                }

                @GetMapping("/index.html")
                String index() {
                    return "index";
                }

                @GetMapping("/integration-marketplace.html")
                String integrationMarketplace() {
                    return "integration-marketplace";
                }

                @GetMapping("/other.html")
                String other() {
                    return "other";
                }

                @GetMapping("/workflow-builder.html")
                String workflowBuilder() {
                    return "workflow-builder";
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
            ContentSecurityPolicyPage.ContentSecurityPolicyPageConfiguration.class
        },
        properties = "bytechef.security.content-security-policy=default-src 'self'")
    class ContentSecurityPolicyPage {

        private static final String VIEWER_POLICY = "default-src 'none'; frame-src 'none'; "
            + "script-src 'self' 'unsafe-inline'; worker-src blob:; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'; form-action 'none'; "
            + "base-uri 'none'; frame-ancestors 'self'";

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
        void testViewerHasOneCombinedPolicy() throws Exception {
            MvcResult mvcResult = mockMvc.perform(get("/app-viewer.html"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Frame-Options"))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getHeaders("Content-Security-Policy")).containsExactly(VIEWER_POLICY);
            assertThat(response.getHeader("Content-Security-Policy")).contains("frame-src 'none'")
                .contains("frame-ancestors 'self'");
        }

        @Test
        void testViewerPolicyIsOneHeaderEvenWhenTheViewerListsFrameAncestorsToo() throws Exception {
            MvcResult mvcResult = mockMvc.perform(get("/app-viewer.html"))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getHeaders("Content-Security-Policy")).hasSize(1);
            assertThat(response.getHeader("Content-Security-Policy")).isNotEqualTo("frame-ancestors 'self'");
        }

        @Test
        void testIndexHtmlStillHasNoPolicy() throws Exception {
            mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
        }

        @Test
        void testSpaRouteKeepsItsHeaders() throws Exception {
            mockMvc.perform(get("/automation/projects"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
        }

        @Test
        void testEmbeddedPageKeepsItsFrameAncestorsOnly() throws Exception {
            mockMvc.perform(get("/automation-hub.html"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Frame-Options"))
                .andExpect(
                    header().stringValues("Content-Security-Policy", "frame-ancestors https://a.example"));
        }

        @Test
        void testApiPathKeepsItsHeaders() throws Exception {
            mockMvc.perform(get("/api/open-probe"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"))
                .andExpect(header().stringValues("Content-Security-Policy", "default-src 'self'"));
        }

        @Test
        void testUnlistedPageIsDeniedWithoutAPolicy() throws Exception {
            mockMvc.perform(get("/other.html"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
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
                Arguments.of("/app%2Dviewer.html", 200, true), Arguments.of("/app%2dviewer.html", 200, true),
                Arguments.of("/%61pp-viewer.html", 200, true), Arguments.of("/app-viewer.html/", 200, false),
                Arguments.of("/app-viewer.html.", 200, false), Arguments.of("/app-viewer.html%20", 200, false),
                Arguments.of("/app-viewer.html%3Fx", 200, false), Arguments.of("/App-Viewer.html", 403, false),
                Arguments.of("/APP-VIEWER.HTML", 403, false), Arguments.of("/app-viewer.HTML", 403, false),
                Arguments.of("/app-viewer.html;a=b", 400, false), Arguments.of("/app-viewer.html/;a=b", 400, false),
                Arguments.of("/app-viewer.html%00", 400, false), Arguments.of("/app-viewer.html%2F", 400, false),
                Arguments.of("/app-viewer.html/.", 400, false), Arguments.of("/app-viewer.html/..", 400, false),
                Arguments.of("//app-viewer.html", 400, false), Arguments.of("/./app-viewer.html", 400, false),
                Arguments.of("/x/../app-viewer.html", 400, false));
        }

        @Test
        void testQueryStringKeepsThePolicy() throws Exception {
            MvcResult mvcResult = mockMvc.perform(get("/app-viewer.html?instance=7"))
                .andExpect(status().isOk())
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getContentAsString()).contains("viewer stand-in");
            assertThat(response.getHeaders("Content-Security-Policy")).containsExactly(VIEWER_POLICY);
            assertThat(response.getHeader("X-Frame-Options")).isNull();
        }

        @TestConfiguration
        static class ContentSecurityPolicyPageConfiguration {

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of(
                    new AuthorizeHttpRequestContributor() {

                        @Override
                        public Map<String, String> getContentSecurityPolicies() {
                            return Map.of("/app-viewer.html", VIEWER_POLICY);
                        }

                        @Override
                        public List<String> getFrameAncestors() {
                            return List.of("'self'");
                        }

                        @Override
                        public List<String> getFrameablePermitAllRequestMatcherPaths() {
                            return List.of("/app-viewer.html");
                        }
                    },
                    new AuthorizeHttpRequestContributor() {

                        @Override
                        public List<String> getFrameAncestors() {
                            return List.of("https://a.example");
                        }

                        @Override
                        public List<String> getFrameablePermitAllRequestMatcherPaths() {
                            return List.of("/automation-hub.html");
                        }
                    },
                    new AuthorizeHttpRequestContributor() {

                        @Override
                        public List<String> getApiPermitAllRequestMatcherPaths() {
                            return List.of("/api/open-probe");
                        }
                    });
            }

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

                @GetMapping("/api/open-probe")
                String apiProbe() {
                    return "ok";
                }

                @GetMapping("/app-viewer.html")
                String appViewer() {
                    return "viewer stand-in";
                }

                @GetMapping("/automation-hub.html")
                String automationHub() {
                    return "automation-hub";
                }

                @GetMapping("/index.html")
                String index() {
                    return "index";
                }

                @GetMapping("/other.html")
                String other() {
                    return "other";
                }
            }
        }
    }

    @Nested
    class DuplicateContentSecurityPolicy {

        @Test
        void testTwoContributorsForOnePathFailAtStartupNamingThePathAndBothContributors() {
            new WebApplicationContextRunner()
                .withUserConfiguration(DuplicateContentSecurityPolicyConfiguration.class, SecurityConfiguration.class)
                .withPropertyValues(
                    "bytechef.security.content-security-policy=default-src 'self'",
                    "bytechef.security.remember-me.key=test")
                .run(context -> {
                    Throwable failure = context.getStartupFailure();

                    assertThat(failure).isNotNull();

                    Throwable rootCause = NestedExceptionUtils.getMostSpecificCause(failure);

                    assertThat(rootCause).isInstanceOf(IllegalStateException.class);
                    assertThat(rootCause.getMessage()).contains("/app-viewer.html")
                        .contains(FirstPolicyContributor.class.getName())
                        .contains(SecondPolicyContributor.class.getName());
                });
        }

        @Configuration
        @EnableConfigurationProperties(ApplicationProperties.class)
        @EnableWebSecurity
        static class DuplicateContentSecurityPolicyConfiguration {

            @Bean
            AuthenticationFailureHandler authenticationFailureHandler() {
                return mock(AuthenticationFailureHandler.class);
            }

            @Bean
            AuthenticationSuccessHandler authenticationSuccessHandler() {
                return mock(AuthenticationSuccessHandler.class);
            }

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of(new FirstPolicyContributor(), new SecondPolicyContributor());
            }

            @Bean
            CorsConfigurationSource corsConfigurationSource() {
                return mock(CorsConfigurationSource.class);
            }

            @Bean
            PasswordEncoder passwordEncoder() {
                return mock(PasswordEncoder.class);
            }

            @Bean
            RememberMeKey rememberMeKey(ApplicationProperties applicationProperties) {
                return new RememberMeKey(applicationProperties);
            }

            @Bean
            RememberMeServices rememberMeServices() {
                return mock(RememberMeServices.class);
            }

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }
        }

        static class FirstPolicyContributor implements AuthorizeHttpRequestContributor {

            @Override
            public Map<String, String> getContentSecurityPolicies() {
                return Map.of("/app-viewer.html", "default-src 'none'");
            }
        }

        static class SecondPolicyContributor implements AuthorizeHttpRequestContributor {

            @Override
            public Map<String, String> getContentSecurityPolicies() {
                return Map.of("/app-viewer.html", "default-src 'none'");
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
            ErrorDispatch.ErrorDispatchConfiguration.class
        })
    class ErrorDispatch {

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
        void testErrorDispatchKeepsTheOriginalStatus() throws Exception {
            mockMvc.perform(
                get("/error")
                    .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 400)
                    .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/oauth2/authorize")
                    .with(request -> {
                        request.setDispatcherType(DispatcherType.ERROR);

                        return request;
                    }))
                .andExpect(status().isBadRequest());
        }

        @Test
        void testDirectErrorPageRequestIsForwardedToTheSpa() throws Exception {
            mockMvc.perform(get("/error"))
                .andExpect(forwardedUrl("/index.html"));
        }

        @TestConfiguration
        static class ErrorDispatchConfiguration {

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of();
            }

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }

            @RestController
            static class ErrorController {

                @GetMapping("/error")
                ResponseEntity<Void> error(HttpServletRequest request) {
                    Object statusCode = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);

                    return ResponseEntity.status(statusCode instanceof Integer status ? status : 500)
                        .build();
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
            RememberMeAutoLogin.RememberMeAutoLoginConfiguration.class
        })
    @TestPropertySource(properties = "bytechef.security.login.enabled=true")
    class RememberMeAutoLogin {

        private static final String COOKIE_TENANT_ID = "000003";
        private static final String FIRST_TENANT_ID = "000002";
        private static final String SERIES = "series";
        private static final String TOKEN_VALUE = "token-value";

        @MockitoBean
        private AuthenticationFailureHandler authenticationFailureHandler;

        @MockitoBean
        private AuthenticationSuccessHandler authenticationSuccessHandler;

        @Autowired
        private AuthenticationSuccessEventRecorder authenticationSuccessEventRecorder;

        @MockitoBean(name = "corsConfigurationSource")
        private CorsConfigurationSource corsConfigurationSource;

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private PasswordEncoder passwordEncoder;

        @MockitoBean
        private PersistentTokenService persistentTokenService;

        @MockitoBean
        private TenantService tenantService;

        @MockitoBean
        private UserDetailsService userDetailsService;

        @MockitoBean
        private UserService userService;

        @Test
        void testRememberMeAutoLoginAuthenticationSuccessEventCarriesTheCookieTenant() throws Exception {
            User user = new User();

            user.setActivated(true);
            user.setId(1L);
            user.setLogin("jane");

            PersistentToken persistentToken = new PersistentToken();

            persistentToken.setSeries(SERIES);
            persistentToken.setTokenDate(LocalDate.now());
            persistentToken.setTokenValue(TOKEN_VALUE);
            persistentToken.setUser(user);

            when(tenantService.isMultiTenantEnabled()).thenReturn(true);
            when(tenantService.getTenantIdsByUserLogin("jane")).thenReturn(List.of(FIRST_TENANT_ID));
            when(persistentTokenService.fetchPersistentToken(SERIES)).thenReturn(Optional.of(persistentToken));
            when(persistentTokenService.refresh(persistentToken)).thenReturn(true);
            when(userService.getUser(1L)).thenReturn(user);
            when(userService.isUserActivated("jane")).thenReturn(true);
            when(userDetailsService.loadUserByUsername("jane"))
                .thenReturn(
                    new org.springframework.security.core.userdetails.User(
                        "jane", "", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

            authenticationSuccessEventRecorder.clear();

            mockMvc.perform(
                get("/api/remember-me-probe")
                    .cookie(new Cookie("remember-me", encodeCookie(SERIES, TOKEN_VALUE, COOKIE_TENANT_ID)))
                    .header("User-Agent", "Test agent"))
                .andExpect(status().isOk());

            Authentication authentication = authenticationSuccessEventRecorder.getAuthentication();

            assertThat(authentication).isInstanceOf(RememberMeAuthenticationToken.class);
            assertThat(authentication.getName()).isEqualTo("jane");
            assertThat(authentication.getDetails())
                .isInstanceOfSatisfying(
                    TenantWebAuthenticationDetails.class,
                    details -> assertThat(details.getTenantId()).isEqualTo(COOKIE_TENANT_ID));
        }

        @Test
        void testRememberMeAutoLoginReissuesTheCsrfCookie() throws Exception {
            User user = new User();

            user.setActivated(true);
            user.setId(1L);
            user.setLogin("jane");

            PersistentToken persistentToken = new PersistentToken();

            persistentToken.setSeries(SERIES);
            persistentToken.setTokenDate(LocalDate.now());
            persistentToken.setTokenValue(TOKEN_VALUE);
            persistentToken.setUser(user);

            when(tenantService.isMultiTenantEnabled()).thenReturn(false);
            when(persistentTokenService.fetchPersistentToken(SERIES)).thenReturn(Optional.of(persistentToken));
            when(persistentTokenService.refresh(persistentToken)).thenReturn(true);
            when(userService.getUser(1L)).thenReturn(user);
            when(userService.isUserActivated("jane")).thenReturn(true);
            when(userDetailsService.loadUserByUsername("jane"))
                .thenReturn(
                    new org.springframework.security.core.userdetails.User(
                        "jane", "", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

            MvcResult mvcResult = mockMvc.perform(
                get("/api/remember-me-probe")
                    .cookie(
                        new Cookie("remember-me", encodeCookie(SERIES, TOKEN_VALUE, "")),
                        new Cookie("XSRF-TOKEN", "previous-token"))
                    .header("User-Agent", "Test agent"))
                .andExpect(status().isOk())
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            List<Cookie> csrfCookies = Arrays.stream(response.getCookies())
                .filter(cookie -> Objects.equals(cookie.getName(), "XSRF-TOKEN"))
                .toList();

            assertThat(csrfCookies).isNotEmpty();

            Cookie lastCsrfCookie = csrfCookies.getLast();

            assertThat(lastCsrfCookie.getValue())
                .isNotBlank()
                .isNotEqualTo("previous-token");
            assertThat(lastCsrfCookie.getMaxAge()).isNotZero();
        }

        @Test
        void testRememberMeSessionEndsWhenTheUserIsDeactivated() throws Exception {
            mockRememberMeUser();

            when(userDetailsService.loadUserByUsername("jane"))
                .thenReturn(
                    new org.springframework.security.core.userdetails.User(
                        "jane", "", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
            when(userService.isUserActivated("jane")).thenReturn(true);

            MockHttpSession session = new MockHttpSession();

            mockMvc.perform(
                get("/api/remember-me-probe")
                    .cookie(new Cookie("remember-me", encodeCookie(SERIES, TOKEN_VALUE, "")))
                    .session(session))
                .andExpect(status().isOk());
            mockMvc.perform(get("/api/remember-me-probe").session(session))
                .andExpect(status().isOk());

            when(userService.isUserActivated("jane")).thenReturn(false);

            mockMvc.perform(get("/api/remember-me-probe").session(session))
                .andExpect(status().isUnauthorized());

            assertThat(session.isInvalid()).isTrue();
        }

        @Test
        void testRememberMeCookieOfADeactivatedUserIsRefused() throws Exception {
            mockRememberMeUser();

            when(userDetailsService.loadUserByUsername("jane"))
                .thenThrow(new UserNotActivatedException("User jane was not activated"));

            MvcResult mvcResult = mockMvc.perform(
                get("/api/remember-me-probe")
                    .cookie(new Cookie("remember-me", encodeCookie(SERIES, TOKEN_VALUE, ""))))
                .andExpect(status().isUnauthorized())
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            Cookie lastRememberMeCookie = Arrays.stream(response.getCookies())
                .filter(cookie -> Objects.equals(cookie.getName(), "remember-me"))
                .toList()
                .getLast();

            assertThat(lastRememberMeCookie.getMaxAge()).isZero();
        }

        @Test
        void testStreamIsLookedUpOnce() throws Exception {
            when(userService.isUserActivated("jane")).thenReturn(true);

            MvcResult mvcResult = mockMvc.perform(
                get("/api/stream-probe").session(createSession("jane", "ROLE_USER")))
                .andExpect(request().asyncStarted())
                .andReturn();

            mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk());

            verify(userService).isUserActivated("jane");
        }

        private void mockRememberMeUser() {
            User user = new User();

            user.setActivated(true);
            user.setId(1L);
            user.setLogin("jane");

            PersistentToken persistentToken = new PersistentToken();

            persistentToken.setSeries(SERIES);
            persistentToken.setTokenDate(LocalDate.now());
            persistentToken.setTokenValue(TOKEN_VALUE);
            persistentToken.setUser(user);

            when(persistentTokenService.fetchPersistentToken(SERIES)).thenReturn(Optional.of(persistentToken));
            when(persistentTokenService.refresh(persistentToken)).thenReturn(true);
            when(userService.getUser(1L)).thenReturn(user);
        }

        private static String encodeCookie(String... cookieTokens) {
            List<String> encodedCookieTokens = Arrays.stream(cookieTokens)
                .map(cookieToken -> URLEncoder.encode(cookieToken, StandardCharsets.UTF_8))
                .toList();

            Base64.Encoder encoder = Base64.getEncoder();

            String cookieValue = String.join(":", encodedCookieTokens);

            return encoder.encodeToString(cookieValue.getBytes(StandardCharsets.UTF_8));
        }

        @TestConfiguration
        static class RememberMeAutoLoginConfiguration {

            @Bean
            AuthenticationSuccessEventRecorder authenticationSuccessEventRecorder() {
                return new AuthenticationSuccessEventRecorder();
            }

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of();
            }

            @Bean
            RememberMeServices rememberMeServices(
                RememberMeKey rememberMeKey, UserDetailsService userDetailsService,
                PersistentTokenService persistentTokenService, TenantService tenantService,
                ObjectProvider<TwoFactorAuthenticationCustomizer> twoFactorAuthenticationCustomizerProvider) {

                return new PersistentTokenRememberMeServices(
                    rememberMeKey, userDetailsService, persistentTokenService, tenantService,
                    twoFactorAuthenticationCustomizerProvider);
            }

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }

            @RestController
            static class RememberMeProbeController {

                @GetMapping("/api/remember-me-probe")
                String rememberMeProbe() {
                    return "ok";
                }

                @GetMapping("/api/stream-probe")
                SseEmitter streamProbe() throws IOException {
                    SseEmitter sseEmitter = new SseEmitter();

                    sseEmitter.send("ok");
                    sseEmitter.complete();

                    return sseEmitter;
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
            PersistentTokenRememberMeServices.class, TwoFactorVerificationFilter.class,
            TwoFactorLogin.TwoFactorLoginConfiguration.class
        },
        properties = "bytechef.security.two-factor-authentication.enabled=true")
    class TwoFactorLogin {

        private static final String CODE = "123456";
        private static final String LOGIN = "jane";

        @MockitoBean
        private AuthenticationFailureHandler authenticationFailureHandler;

        @MockitoBean(name = "corsConfigurationSource")
        private CorsConfigurationSource corsConfigurationSource;

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private PersistentTokenService persistentTokenService;

        @MockitoBean
        private TenantService tenantService;

        @MockitoBean
        private UserDetailsService userDetailsService;

        @MockitoBean
        private UserService userService;

        @Test
        void testRememberMeCookieIsIssuedOnlyAfterTheCodeIsVerified() throws Exception {
            User user = new User();

            user.setId(1L);
            user.setLogin(LOGIN);
            user.setTotpEnabled(true);

            when(userService.fetchUser(1L)).thenReturn(Optional.of(user));
            when(userService.fetchUserByLogin(LOGIN)).thenReturn(Optional.of(user));
            when(userService.verifyTotpCode(LOGIN, CODE)).thenReturn(true);
            when(userDetailsService.loadUserByUsername(LOGIN)).thenReturn(
                new org.springframework.security.core.userdetails.User(
                    LOGIN, "{noop}password", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

            MvcResult loginResult = mockMvc.perform(
                post("/api/authentication")
                    .with(csrf())
                    .param("username", LOGIN)
                    .param("password", "password")
                    .param("remember-me", "true"))
                .andExpect(status().isAccepted())
                .andExpect(cookie().doesNotExist("remember-me"))
                .andReturn();

            verify(persistentTokenService, never()).save(any(PersistentToken.class));

            MockHttpServletRequest loginRequest = loginResult.getRequest();

            MockHttpSession session = (MockHttpSession) Objects.requireNonNull(loginRequest.getSession(false));

            mockMvc.perform(get("/api/two-factor-probe").session(session))
                .andExpect(status().isForbidden());

            assertThat(session.isInvalid()).isFalse();
            verify(userService, never()).isUserActivated(LOGIN);

            mockMvc.perform(
                post("/api/mfa/verify")
                    .servletPath("/api/mfa/verify")
                    .with(csrf())
                    .session(session)
                    .content("{\"code\":\"" + CODE + "\"}"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("remember-me"));

            verify(persistentTokenService).save(any(PersistentToken.class));
        }

        @TestConfiguration
        static class TwoFactorLoginConfiguration {

            @Bean
            AuthenticationSuccessHandler authenticationSuccessHandler() {
                return (request, response, authentication) -> {
                    SecurityContext securityContext = SecurityContextHolder.getContext();

                    securityContext.setAuthentication(new TwoFactorAuthentication(authentication));

                    new HttpSessionSecurityContextRepository().saveContext(securityContext, request, response);

                    response.setStatus(HttpStatus.ACCEPTED.value());
                };
            }

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of();
            }

            @Bean
            ObjectMapper objectMapper() {
                return new ObjectMapper();
            }

            @Bean
            PasswordEncoder passwordEncoder() {
                return PasswordEncoderFactories.createDelegatingPasswordEncoder();
            }

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }

            @Bean
            TwoFactorAuthenticationCustomizer twoFactorAuthenticationCustomizer() {
                return authentication -> true;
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
            ActuatorHttpBasic.ActuatorHttpBasicConfiguration.class
        },
        properties = {
            "bytechef.security.system.username=" + ActuatorHttpBasic.SYSTEM_USERNAME,
            "bytechef.security.system.password=" + ActuatorHttpBasic.SYSTEM_PASSWORD
        })
    class ActuatorHttpBasic {

        private static final String SYSTEM_PASSWORD = "system-password";
        private static final String SYSTEM_USERNAME = "system_admin";

        @Autowired
        private ApplicationEventRecorder applicationEventRecorder;

        @MockitoBean
        private AuthenticationFailureHandler authenticationFailureHandler;

        @MockitoBean
        private AuthenticationSuccessHandler authenticationSuccessHandler;

        @MockitoBean(name = "corsConfigurationSource")
        private CorsConfigurationSource corsConfigurationSource;

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private RememberMeServices rememberMeServices;

        @MockitoBean
        private UserService userService;

        @Test
        void testSystemUserPublishesCredentialAuthenticationSuccessEventInsteadOfLogin() throws Exception {
            applicationEventRecorder.clear();

            mockMvc.perform(get("/actuator/probe").with(httpBasic(SYSTEM_USERNAME, SYSTEM_PASSWORD)))
                .andExpect(status().isOk());

            assertThat(applicationEventRecorder.getEvents(AbstractAuthenticationEvent.class)).isEmpty();
            assertThat(applicationEventRecorder.getEvents(CredentialAuthenticationSuccessEvent.class))
                .singleElement()
                .satisfies(credentialAuthenticationSuccessEvent -> {
                    Authentication authentication = credentialAuthenticationSuccessEvent.getAuthentication();

                    assertThat(authentication).isInstanceOf(UsernamePasswordAuthenticationToken.class);
                    assertThat(authentication.getName()).isEqualTo(SYSTEM_USERNAME);
                    assertThat(credentialAuthenticationSuccessEvent.getCredentialType())
                        .isEqualTo(CredentialType.HTTP_BASIC);
                });
        }

        @Test
        void testWrongSystemPasswordPublishesAuthenticationFailureEvent() throws Exception {
            applicationEventRecorder.clear();

            mockMvc.perform(get("/actuator/probe").with(httpBasic(SYSTEM_USERNAME, "wrong-password")))
                .andExpect(status().isUnauthorized());

            assertThat(applicationEventRecorder.getEvents(CredentialAuthenticationSuccessEvent.class)).isEmpty();
            assertThat(applicationEventRecorder.getEvents(AuthenticationFailureBadCredentialsEvent.class))
                .singleElement()
                .satisfies(authenticationFailureBadCredentialsEvent -> {
                    Authentication authentication = authenticationFailureBadCredentialsEvent.getAuthentication();

                    assertThat(authentication.getName()).isEqualTo(SYSTEM_USERNAME);
                });
        }

        @Test
        void testSystemUserIsNotLookedUp() throws Exception {
            mockMvc.perform(get("/actuator/probe").with(httpBasic(SYSTEM_USERNAME, SYSTEM_PASSWORD)))
                .andExpect(status().isOk());
            mockMvc.perform(
                get("/api/system-probe").session(createSession(SYSTEM_USERNAME, AuthorityConstants.SYSTEM_ADMIN)))
                .andExpect(status().isOk());

            verifyNoInteractions(userService);
        }

        @TestConfiguration
        static class ActuatorHttpBasicConfiguration {

            @Bean
            ApplicationEventRecorder applicationEventRecorder() {
                return new ApplicationEventRecorder();
            }

            @Bean
            AuthenticationEventPublisher authenticationEventPublisher(
                ApplicationEventPublisher applicationEventPublisher) {

                return new DefaultAuthenticationEventPublisher(applicationEventPublisher);
            }

            @Bean
            List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
                return List.of();
            }

            @Bean
            PasswordEncoder passwordEncoder() {
                return PasswordEncoderFactories.createDelegatingPasswordEncoder();
            }

            @Bean
            List<SecurityConfigurerContributor> securityConfigurerContributors() {
                return List.of();
            }

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }

            @RestController
            static class ActuatorProbeController {

                @GetMapping("/actuator/probe")
                String actuatorProbe() {
                    return "ok";
                }

                @GetMapping("/api/system-probe")
                String systemProbe() {
                    return "ok";
                }
            }
        }
    }

    private static MockHttpSession createSession(String login, String authority) {
        MockHttpSession session = new MockHttpSession();

        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated(
                    login, null, List.of(new SimpleGrantedAuthority(authority)))));

        return session;
    }

    static class ApplicationEventRecorder implements ApplicationListener<ApplicationEvent> {

        private final List<ApplicationEvent> applicationEvents = new CopyOnWriteArrayList<>();

        @Override
        public void onApplicationEvent(ApplicationEvent applicationEvent) {
            applicationEvents.add(applicationEvent);
        }

        void clear() {
            applicationEvents.clear();
        }

        <T extends ApplicationEvent> List<T> getEvents(Class<T> eventClass) {
            return applicationEvents.stream()
                .filter(eventClass::isInstance)
                .map(eventClass::cast)
                .toList();
        }
    }

    static class AuthenticationSuccessEventRecorder implements ApplicationListener<AuthenticationSuccessEvent> {

        private final List<AuthenticationSuccessEvent> authenticationSuccessEvents = new CopyOnWriteArrayList<>();

        @Override
        public void onApplicationEvent(AuthenticationSuccessEvent authenticationSuccessEvent) {
            authenticationSuccessEvents.add(authenticationSuccessEvent);
        }

        void clear() {
            authenticationSuccessEvents.clear();
        }

        Authentication getAuthentication() {
            return authenticationSuccessEvents.stream()
                .map(AuthenticationSuccessEvent::getAuthentication)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No AuthenticationSuccessEvent was published"));
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class, LoginConfiguration.class
        })
    @TestPropertySource(properties = "bytechef.security.login.enabled=false")
    class LoginDisabled {

        @MockitoBean(name = "corsConfigurationSource")
        private CorsConfigurationSource corsConfigurationSource;

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private PasswordEncoder passwordEncoder;

        @MockitoBean
        private UserService userService;

        @Test
        void testLoginEndpointIsNotServed() throws Exception {
            mockMvc.perform(post("/api/authentication")
                .param("username", "admin")
                .param("password", "admin")
                .with(csrf()))
                .andExpect(status().isUnauthorized());
        }

        @Test
        void testRememberMeCookieIsIgnored() throws Exception {
            mockMvc.perform(get("/api/ping").cookie(new Cookie("remember-me", "abc")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Set-Cookie"));
        }

        @Test
        void testSessionAuthenticationIsHonored() throws Exception {
            when(userService.isUserActivated("admin")).thenReturn(true);

            mockMvc.perform(get("/api/ping").with(user("admin")))
                .andExpect(status().isOk());

            when(userService.isUserActivated("admin")).thenReturn(false);

            mockMvc.perform(get("/api/ping").with(user("admin")))
                .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class, LoginConfiguration.class
        })
    @TestPropertySource(properties = "bytechef.security.login.enabled=false")
    class LoginDisabledWithoutUserServices {

        @MockitoBean(name = "corsConfigurationSource")
        private CorsConfigurationSource corsConfigurationSource;

        @MockitoBean
        private PasswordEncoder passwordEncoder;

        @Test
        void testContextStartsWithoutUserServices() {
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class, LoginConfiguration.class
        })
    class LoginEnabled {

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
        void testLoginEndpointIsServed() throws Exception {
            mockMvc.perform(post("/api/authentication")
                .param("username", "admin")
                .param("password", "admin")
                .with(csrf()))
                .andExpect(status().isOk());

            verify(authenticationFailureHandler).onAuthenticationFailure(any(), any(), any());
        }
    }

    @TestConfiguration
    static class LoginConfiguration {

        @Bean
        List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors() {
            return List.of();
        }

        @Bean
        List<SecurityConfigurerContributor> securityConfigurerContributors() {
            return List.of();
        }

        @Bean
        List<SpaWebFilterContributor> spaWebFilterContributors() {
            return List.of();
        }

        @RestController
        static class PingController {

            @GetMapping("/api/ping")
            String ping() {
                return "pong";
            }
        }
    }
}

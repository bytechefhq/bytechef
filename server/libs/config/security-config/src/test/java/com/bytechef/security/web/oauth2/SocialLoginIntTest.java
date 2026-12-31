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

package com.bytechef.security.web.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jdbc.config.AuditingJdbcConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.nimbusds.jose.JOSEException;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.AbstractJdbcConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

/**
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc
@SpringBootTest(
    classes = SocialLoginIntTest.SocialLoginIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ce",
        "bytechef.security.social-login.enabled=true",
        "bytechef.security.social-login.github.client-id=" + TestSocialProviderServer.CLIENT_ID,
        "bytechef.security.social-login.github.client-secret=client-secret",
        "bytechef.security.social-login.google.client-id=" + TestSocialProviderServer.CLIENT_ID,
        "bytechef.security.social-login.google.client-secret=client-secret",
        "bytechef.security.sso.enabled=false",
        "bytechef.sign-up.enabled=true",
        "bytechef.tenant.mode=single",
        "spring.liquibase.contexts=user"
    })
class SocialLoginIntTest {

    private static final String EMAIL = "social@example.com";
    private static final String LOGIN = "social";
    private static final String WHO_AM_I_PATH = "/api/platform/internal/who-am-i";

    @MockitoBean
    private AuthenticationFailureHandler authenticationFailureHandler;

    @MockitoBean
    private AuthenticationSuccessHandler authenticationSuccessHandler;

    @MockitoBean(name = "corsConfigurationSource")
    private CorsConfigurationSource corsConfigurationSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RememberMeServices rememberMeServices;

    @Autowired
    private TestSocialProviderServer testSocialProviderServer;

    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void afterEach() {
        testSocialProviderServer.setEmailVerified(true);

        userRepository.deleteAll();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "github", "google"
    })
    void testExistingUserIsSignedIn(String registrationId) throws Exception {
        long userId = saveUser(true, null, false, null);

        MockHttpSession session = new MockHttpSession();

        signIn(session, registrationId).andExpect(redirectedUrl("/oauth2/redirect"));

        assertSignedIn(session);

        User user = getUser(userId);

        assertThat(user.getAuthProvider()).isEqualToIgnoringCase(registrationId);
        assertThat(user.getProviderId()).isEqualTo(TestSocialProviderServer.PROVIDER_ID);
    }

    @ParameterizedTest
    @CsvSource({
        "github,false", "github,true", "google,false", "google,true"
    })
    void testDeactivatedUserIsRefused(String registrationId, boolean linked) throws Exception {
        long userId = saveUser(false, null, true, linked ? registrationId.toUpperCase() : null);

        MockHttpSession session = new MockHttpSession();

        signIn(session, registrationId).andExpect(redirectedUrl("/login?error=oauth2"));

        mockMvc.perform(get(WHO_AM_I_PATH).session(session))
            .andExpect(status().isUnauthorized());

        User user = getUser(userId);

        assertThat(user.getFirstName()).isEqualTo("Stored");
        assertThat(user.isActivated()).isFalse();
        assertThat(user.getAuthProvider()).isEqualTo(linked ? registrationId.toUpperCase() : "LOCAL");
    }

    @ParameterizedTest
    @CsvSource({
        "github,false", "github,true", "google,false", "google,true"
    })
    void testAccountWithAnActivationKeyIsActivated(String registrationId, boolean invited) throws Exception {
        long userId = saveUser(false, "activation-key", invited, null);

        MockHttpSession session = new MockHttpSession();

        signIn(session, registrationId).andExpect(redirectedUrl("/oauth2/redirect"));

        assertSignedIn(session);

        User user = getUser(userId);

        assertThat(user.getActivationKey()).isNull();
        assertThat(user.isActivated()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "github,false", "github,true", "google,false", "google,true"
    })
    void testDeactivationOrDeletionEndsTheSession(String registrationId, boolean deleted) throws Exception {
        long userId = saveUser(true, null, false, null);

        MockHttpSession firstSession = new MockHttpSession();
        MockHttpSession secondSession = new MockHttpSession();

        signIn(firstSession, registrationId).andExpect(redirectedUrl("/oauth2/redirect"));
        signIn(secondSession, registrationId).andExpect(redirectedUrl("/oauth2/redirect"));

        assertSignedIn(firstSession);
        assertSignedIn(secondSession);

        if (deleted) {
            jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);
        } else {
            jdbcTemplate.update("UPDATE \"user\" SET activated = false WHERE id = ?", userId);
        }

        for (MockHttpSession session : List.of(firstSession, secondSession)) {
            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isUnauthorized());

            assertThat(session.isInvalid()).isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "github", "google"
    })
    void testFirstPersonRegistersFromTheRegisterPage(String registrationId) throws Exception {
        MockHttpSession session = new MockHttpSession();

        finishSignIn(session, registrationId, startSignIn(session, registrationId, true))
            .andExpect(redirectedUrl("/oauth2/redirect"));

        mockMvc.perform(get(WHO_AM_I_PATH).session(session))
            .andExpect(status().isOk())
            .andExpect(content().string(EMAIL));

        assertThat(userRepository.findActiveUserIdsByAuthorityName("ROLE_ADMIN")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "github", "google"
    })
    void testSecondPersonIsToldThatTheOrganizationExists(String registrationId) throws Exception {
        saveUser(true, null, false, null);

        jdbcTemplate.update("UPDATE \"user\" SET email = 'first@example.com'");

        MockHttpSession session = new MockHttpSession();

        finishSignIn(session, registrationId, startSignIn(session, registrationId, true))
            .andExpect(redirectedUrl("/login?error=oauth2&reason=organization_exists"));

        assertThat(userRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "github", "google"
    })
    void testLoginPageDoesNotRegister(String registrationId) throws Exception {
        signIn(new MockHttpSession(), registrationId)
            .andExpect(redirectedUrl("/login?error=oauth2&reason=account_not_found"));

        assertThat(userRepository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "github", "google"
    })
    void testAbandonedRegistrationDoesNotMarkALaterSignIn(String registrationId) throws Exception {
        MockHttpSession session = new MockHttpSession();

        startSignIn(session, registrationId, true);

        signIn(session, registrationId)
            .andExpect(redirectedUrl("/login?error=oauth2&reason=account_not_found"));

        assertThat(userRepository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "github", "google"
    })
    void testCallbackParameterDoesNotRegister(String registrationId) throws Exception {
        MockHttpSession session = new MockHttpSession();

        String state = startSignIn(session, registrationId, false);

        mockMvc.perform(
            get("/login/oauth2/code/" + registrationId).session(session)
                .param("code", "code")
                .param("registration", "true")
                .param("state", state))
            .andExpect(redirectedUrl("/login?error=oauth2&reason=account_not_found"));

        assertThat(userRepository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "github", "google"
    })
    void testUnverifiedEmailDoesNotRegister(String registrationId) throws Exception {
        testSocialProviderServer.setEmailVerified(false);

        MockHttpSession session = new MockHttpSession();

        finishSignIn(session, registrationId, startSignIn(session, registrationId, true))
            .andExpect(redirectedUrl("/login?error=oauth2&reason=email_not_verified"));

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void testProviderThatIsNotConfiguredReturnsToTheLoginPage() throws Exception {
        mockMvc.perform(get("/oauth2/authorization/unknown"))
            .andExpect(redirectedUrl("/login?error=oauth2"));
    }

    private void assertSignedIn(MockHttpSession session) throws Exception {
        mockMvc.perform(get(WHO_AM_I_PATH).session(session))
            .andExpect(status().isOk())
            .andExpect(content().string(LOGIN));
    }

    private static String getQueryParam(MultiValueMap<String, String> queryParams, String name) {
        String value = queryParams.getFirst(name);

        return value == null ? null : UriUtils.decode(value, "UTF-8");
    }

    private User getUser(long userId) {
        return userRepository.findById(userId)
            .orElseThrow();
    }

    private long saveUser(boolean activated, String activationKey, boolean invited, String authProvider) {
        User user = new User();

        user.setActivated(activated);
        user.setActivationKey(activationKey);
        user.setEmail(EMAIL);
        user.setFirstName("Stored");
        user.setInvited(invited);
        user.setLogin(LOGIN);
        user.setPassword(RandomStringUtils.secure()
            .nextAlphanumeric(60));

        if (authProvider != null) {
            user.setAuthProvider(authProvider);
            user.setProviderId(TestSocialProviderServer.PROVIDER_ID);
        }

        User savedUser = userRepository.save(user);

        return Objects.requireNonNull(savedUser.getId());
    }

    private ResultActions finishSignIn(MockHttpSession session, String registrationId, String state)
        throws Exception {

        return mockMvc.perform(
            get("/login/oauth2/code/" + registrationId).session(session)
                .param("code", "code")
                .param("state", state));
    }

    private ResultActions signIn(MockHttpSession session, String registrationId) throws Exception {
        return finishSignIn(session, registrationId, startSignIn(session, registrationId, false));
    }

    private String startSignIn(MockHttpSession session, String registrationId, boolean registration)
        throws Exception {

        MockHttpServletRequestBuilder requestBuilder = get("/oauth2/authorization/" + registrationId).session(session);

        if (registration) {
            requestBuilder.param("registration", "true");
        }

        MvcResult mvcResult = mockMvc.perform(requestBuilder)
            .andExpect(status().is3xxRedirection())
            .andReturn();

        String redirectedUrl = Objects.requireNonNull(
            mvcResult.getResponse()
                .getRedirectedUrl());

        assertThat(redirectedUrl).doesNotContain("registration");

        UriComponents uriComponents = UriComponentsBuilder.fromUri(URI.create(redirectedUrl))
            .build();

        MultiValueMap<String, String> queryParams = uriComponents.getQueryParams();

        testSocialProviderServer.setNonce(getQueryParam(queryParams, "nonce"));
        testSocialProviderServer.setUser(EMAIL);

        return getQueryParam(queryParams, "state");
    }

    @ComponentScan(
        basePackages = {
            "com.bytechef.encryption", "com.bytechef.platform.user", "com.bytechef.security.config",
            "com.bytechef.security.web.oauth2"
        },
        excludeFilters = @Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class))
    @Configuration
    @EnableAutoConfiguration
    @EnableConfigurationProperties(ApplicationProperties.class)
    @Import({
        AuditingJdbcConfiguration.class, CacheConfiguration.class, LiquibaseConfiguration.class,
        PostgreSQLContainerConfiguration.class
    })
    static class SocialLoginIntTestConfiguration extends AbstractJdbcConfiguration {

        @Bean
        static BeanPostProcessor clientRegistrationBeanPostProcessor(
            TestSocialProviderServer testSocialProviderServer) {

            return new BeanPostProcessor() {

                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof InMemoryClientRegistrationRepository clientRegistrationRepository) {
                        return new InMemoryClientRegistrationRepository(
                            testSocialProviderServer.redirect(
                                clientRegistrationRepository.findByRegistrationId("github")),
                            testSocialProviderServer.redirect(
                                clientRegistrationRepository.findByRegistrationId("google")));
                    }

                    return bean;
                }
            };
        }

        @Bean
        EncryptionKey encryptionKey() {
            return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
        }

        @Bean
        MailService mailService() {
            return Mockito.mock(MailService.class);
        }

        @Bean
        TenantService tenantService() {
            return Mockito.mock(TenantService.class);
        }

        @Bean
        static TestSocialProviderServer testSocialProviderServer() throws IOException, JOSEException {
            return new TestSocialProviderServer();
        }

        @RestController
        static class WhoAmIController {

            @GetMapping(WHO_AM_I_PATH)
            String whoAmI() {
                return SecurityUtils.fetchCurrentUserLogin()
                    .orElse("nobody");
            }
        }
    }
}

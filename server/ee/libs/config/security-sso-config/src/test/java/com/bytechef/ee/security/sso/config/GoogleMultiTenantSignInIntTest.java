/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jdbc.config.AuditingJdbcConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.TenantPrincipal;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.web.security.config.UserAuthorizeHttpRequestContributor;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.security.web.oauth2.SocialAccountLink;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.sql.BaseDataSource;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.AbstractJdbcConfiguration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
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
 * @version ee
 *
 * @author Ivica Cardic
 */
class GoogleMultiTenantSignInIntTest {

    private static final String EMAIL = "someone@example.com";
    private static final String PASSWORD_HASH = "x".repeat(60);
    private static final String WHO_AM_I_PATH = "/api/platform/internal/who-am-i";

    @AutoConfigureMockMvc
    @SpringBootTest(
        classes = GoogleSignIn.GoogleSignInTestConfiguration.class,
        properties = {
            "bytechef.edition=ee",
            "bytechef.security.content-security-policy=default-src 'self'",
            "bytechef.security.remember-me.key=google-multi-tenant-sign-in-int-test",
            "bytechef.security.social-login.enabled=true",
            "bytechef.security.social-login.google.client-id=" + TestIdentityProviderServer.CLIENT_ID,
            "bytechef.security.social-login.google.client-secret=client-secret",
            "bytechef.tenant.mode=multi",
            "spring.liquibase.contexts=user"
        })
    abstract static class GoogleSignIn {

        @Autowired
        private ApplicationProperties applicationProperties;

        @MockitoBean
        private AuthenticationFailureHandler authenticationFailureHandler;

        @MockitoBean
        private AuthenticationSuccessHandler authenticationSuccessHandler;

        @MockitoBean(name = "corsConfigurationSource")
        private CorsConfigurationSource corsConfigurationSource;

        @Autowired
        protected MockMvc mockMvc;

        @MockitoBean
        private RememberMeServices rememberMeServices;

        @Autowired
        protected TenantService tenantService;

        @Autowired
        protected TestIdentityProviderServer testIdentityProviderServer;

        @MockitoBean
        private UserDetailsService userDetailsService;

        @Autowired
        protected UserRepository userRepository;

        @BeforeEach
        void beforeEach() {
            setSignUpEnabled(true);
        }

        @AfterEach
        void afterEach() {
            assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);

            setSignUpEnabled(true);

            for (String tenantId : tenantService.getTenantIds()) {
                tenantService.deleteTenant(tenantId);
            }

            userRepository.deleteAll();
        }

        @Test
        void testNewPersonIsSignedInToATenantOfTheirOwn() throws Exception {
            MockHttpSession session = new MockHttpSession();

            signInWithGoogle(session, EMAIL, true).andExpect(redirectedUrl("/oauth2/redirect"));

            String tenantId = getOnlyTenantId();

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);
            assertThat(getUsers(tenantId))
                .extracting(User::getEmail, User::getAuthProvider, User::isActivated)
                .containsExactly(tuple(EMAIL, "GOOGLE", true));
            assertThat(userRepository.count()).isZero();

            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(EMAIL + " admin=true"));

            verify(rememberMeServices, atLeastOnce()).loginSuccess(
                any(), any(),
                argThat(
                    authentication -> authentication.getPrincipal() instanceof TenantPrincipal tenantPrincipal &&
                        tenantId.equals(tenantPrincipal.getTenantId())));
        }

        @Test
        void testRegisteredPersonSignsInFromTheLoginPage() throws Exception {
            signInWithGoogle(new MockHttpSession(), EMAIL, true).andExpect(redirectedUrl("/oauth2/redirect"));

            String tenantId = getOnlyTenantId();
            MockHttpSession session = new MockHttpSession();

            signInWithGoogle(session, EMAIL, false).andExpect(redirectedUrl("/oauth2/redirect"));

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);
            assertThat(getOnlyTenantId()).isEqualTo(tenantId);
        }

        @Test
        void testDeactivationInTheTenantEndsTheSession() throws Exception {
            MockHttpSession session = new MockHttpSession();

            signInWithGoogle(session, EMAIL, true).andExpect(redirectedUrl("/oauth2/redirect"));

            String tenantId = getOnlyTenantId();

            User user = getUsers(tenantId).getFirst();

            user.setActivated(false);

            TenantContext.runWithTenantId(tenantId, () -> userRepository.save(user));

            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isUnauthorized());

            assertThat(session.isInvalid()).isTrue();

            signInWithGoogle(new MockHttpSession(), EMAIL, true).andExpect(redirectedUrl("/login?error=oauth2"));
        }

        @ParameterizedTest
        @ValueSource(booleans = {
            false, true
        })
        void testActivePersonWithAPasswordKeepsTheirAccount(boolean registration) throws Exception {
            String tenantId = tenantService.createTenant();

            saveMember(tenantId, EMAIL);

            signInWithGoogle(new MockHttpSession(), EMAIL, registration)
                .andExpect(redirectedUrl("/login?error=oauth2&reason=account_not_linked"));

            assertThat(getUsers(tenantId))
                .extracting(User::getAuthProvider, User::getPassword)
                .containsExactly(tuple("LOCAL", PASSWORD_HASH));
            assertThat(getOnlyTenantId()).isEqualTo(tenantId);
        }

        @Test
        void testRefusalKeepsTheSessionOfASignedInPerson() throws Exception {
            MockHttpSession session = new MockHttpSession();

            signInWithGoogle(session, EMAIL, true).andExpect(redirectedUrl("/oauth2/redirect"));

            String tenantId = getOnlyTenantId();

            saveMember(tenantId, "member@example.com");

            signIn(session, "google", "subject-2", "member@example.com", false)
                .andExpect(redirectedUrl("/login?error=oauth2&reason=account_not_linked"));

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);

            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(EMAIL + " admin=true"));
        }

        @Test
        void testFailedSignInKeepsTheSessionOfASignedInPerson() throws Exception {
            MockHttpSession session = new MockHttpSession();

            signInWithGoogle(session, EMAIL, true).andExpect(redirectedUrl("/oauth2/redirect"));

            String tenantId = getOnlyTenantId();

            MvcResult mvcResult = mockMvc.perform(get("/oauth2/authorization/google").session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();

            List<MockHttpServletRequestBuilder> requestBuilders = List.of(
                get("/login/oauth2/code/google").param("error", "access_denied")
                    .param("state", getQueryParam(mvcResult, "state")),
                get("/login/oauth2/code/google").param("code", "code")
                    .param("state", "unknown"),
                get("/login/oauth2/code/google"),
                get("/oauth2/authorization/github"));

            for (MockHttpServletRequestBuilder requestBuilder : requestBuilders) {
                mockMvc.perform(requestBuilder.session(session))
                    .andExpect(redirectedUrl("/login?error=oauth2"));

                assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);

                mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                    .andExpect(status().isOk())
                    .andExpect(content().string(EMAIL + " admin=true"));
            }
        }

        @Test
        void testSignedInPersonLinksInTheirOwnTenant() throws Exception {
            String tenantId = tenantService.createTenant();

            saveMember(tenantId, "member@example.com");

            MockHttpSession session = createSignedInSession(tenantId, "member@example.com");

            linkGoogle(session).andExpect(redirectedUrl("/oauth2/redirect?link=linked"));

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);
            assertThat(getUsers(tenantId))
                .extracting(User::getEmail, User::getAuthProvider, User::getPassword)
                .containsExactly(tuple("member@example.com", "GOOGLE", PASSWORD_HASH));

            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string("member@example.com admin=false"));

            MockHttpSession secondSession = new MockHttpSession();

            signInWithGoogle(secondSession, EMAIL, false).andExpect(redirectedUrl("/oauth2/redirect"));

            assertThat(secondSession.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);
        }

        @Test
        void testIdentityOfAnotherTenantIsNotLinked() throws Exception {
            signInWithGoogle(new MockHttpSession(), EMAIL, true).andExpect(redirectedUrl("/oauth2/redirect"));

            String tenantId = tenantService.createTenant();

            saveMember(tenantId, "member@example.com");

            MockHttpSession session = createSignedInSession(tenantId, "member@example.com");

            linkGoogle(session).andExpect(redirectedUrl("/oauth2/redirect?link=identity_already_linked"));

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);
            assertThat(getUsers(tenantId)).extracting(User::getAuthProvider)
                .containsExactly("LOCAL");
        }

        @Test
        void testCancellingALinkKeepsTheSession() throws Exception {
            String tenantId = tenantService.createTenant();

            saveMember(tenantId, "member@example.com");

            MockHttpSession session = createSignedInSession(tenantId, "member@example.com");

            MvcResult mvcResult = startLink(session);

            mockMvc.perform(
                get("/login/oauth2/code/google").session(session)
                    .param("error", "access_denied")
                    .param("state", getQueryParam(mvcResult, "state")))
                .andExpect(redirectedUrl("/oauth2/redirect?link=cancelled"));

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);

            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isOk());
        }

        @Test
        void testRefusalsSayWhy() throws Exception {
            signInWithGoogle(new MockHttpSession(), EMAIL, false)
                .andExpect(redirectedUrl("/login?error=oauth2&reason=account_not_found"));

            setSignUpEnabled(false);

            signInWithGoogle(new MockHttpSession(), EMAIL, true)
                .andExpect(redirectedUrl("/login?error=oauth2&reason=sign_up_disabled"));

            assertThat(tenantService.getTenantIds()).isEmpty();

            verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
        }

        protected static String getQueryParam(MvcResult mvcResult, String name) {
            String redirectedUrl = Objects.requireNonNull(
                mvcResult.getResponse()
                    .getRedirectedUrl());

            UriComponents uriComponents = UriComponentsBuilder.fromUri(URI.create(redirectedUrl))
                .build();

            MultiValueMap<String, String> queryParams = uriComponents.getQueryParams();

            return UriUtils.decode(Objects.requireNonNull(queryParams.getFirst(name)), "UTF-8");
        }

        protected List<User> getUsers(String tenantId) {
            return TenantContext.callWithTenantId(tenantId, () -> List.copyOf(userRepository.findAll()));
        }

        protected void saveMember(String tenantId, String email) {
            User user = new User();

            user.setActivated(true);
            user.setEmail(email);
            user.setLogin(email);
            user.setPassword(PASSWORD_HASH);

            TenantContext.runWithTenantId(tenantId, () -> userRepository.save(user));
        }

        protected ResultActions signIn(
            MockHttpSession session, String registrationId, String email, boolean registration) throws Exception {

            return signIn(session, registrationId, "subject", email, registration);
        }

        protected ResultActions signIn(
            MockHttpSession session, String registrationId, String subject, String email, boolean registration)
            throws Exception {

            MvcResult mvcResult = mockMvc.perform(
                get("/oauth2/authorization/" + registrationId + (registration ? "?registration=true" : ""))
                    .session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();

            testIdentityProviderServer.issueIdToken(
                getQueryParam(mvcResult, "nonce"), subject, email, Map.of("email_verified", true));

            return mockMvc.perform(
                get("/login/oauth2/code/" + registrationId).session(session)
                    .param("code", "code")
                    .param("state", getQueryParam(mvcResult, "state")));
        }

        @Test
        void testLinkWithAProviderThatIsNotConfiguredKeepsTheSession() throws Exception {
            String tenantId = tenantService.createTenant();

            saveMember(tenantId, "member@example.com");

            MockHttpSession session = createSignedInSession(tenantId, "member@example.com");

            mockMvc.perform(get("/oauth2/authorization/github?link=true").session(session))
                .andExpect(redirectedUrl("/oauth2/redirect?link=failed"));

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);

            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isOk());
        }

        @Test
        void testLinkFinishedInAnotherTenantIsRefused() throws Exception {
            String tenantId = tenantService.createTenant();
            String otherTenantId = tenantService.createTenant();

            saveMember(tenantId, "member@example.com");
            saveMember(otherTenantId, "member@example.com");

            MockHttpSession session = createSignedInSession(tenantId, "member@example.com");

            MvcResult mvcResult = startLink(session);

            MockHttpSession otherSession = createSignedInSession(otherTenantId, "member@example.com");

            for (String name : List.of(
                TenantConstants.CURRENT_TENANT_ID,
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY)) {

                session.setAttribute(name, otherSession.getAttribute(name));
            }

            testIdentityProviderServer.issueIdToken(
                getQueryParam(mvcResult, "nonce"), "subject", EMAIL, Map.of("email_verified", true));

            mockMvc.perform(
                get("/login/oauth2/code/google").session(session)
                    .param("code", "code")
                    .param("state", getQueryParam(mvcResult, "state")))
                .andExpect(redirectedUrl("/oauth2/redirect?link=link_expired"));

            assertThat(getUsers(tenantId)).extracting(User::getAuthProvider)
                .containsExactly("LOCAL");
            assertThat(getUsers(otherTenantId)).extracting(User::getAuthProvider)
                .containsExactly("LOCAL");
        }

        private static MockHttpSession createSignedInSession(String tenantId, String login) {
            MockHttpSession session = new MockHttpSession();

            TenantUser tenantUser = new TenantUser(login, "", List.of(), tenantId);

            session.setAttribute(TenantConstants.CURRENT_TENANT_ID, tenantId);
            session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(
                    UsernamePasswordAuthenticationToken.authenticated(tenantUser, null, List.of())));

            return session;
        }

        private ResultActions linkGoogle(MockHttpSession session) throws Exception {
            MvcResult mvcResult = startLink(session);

            testIdentityProviderServer.issueIdToken(
                getQueryParam(mvcResult, "nonce"), "subject", EMAIL, Map.of("email_verified", true));

            return mockMvc.perform(
                get("/login/oauth2/code/google").session(session)
                    .param("code", "code")
                    .param("state", getQueryParam(mvcResult, "state")));
        }

        private MvcResult startLink(MockHttpSession session) throws Exception {
            MockHttpServletRequest request = new MockHttpServletRequest();

            request.setSession(session);

            SocialAccountLink.permit(request, "GOOGLE");

            return mockMvc.perform(get("/oauth2/authorization/google?link=true").session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        }

        private String getOnlyTenantId() {
            List<String> tenantIds = tenantService.getTenantIds();

            assertThat(tenantIds).hasSize(1);

            return tenantIds.getFirst();
        }

        private void setSignUpEnabled(boolean enabled) {
            ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

            signUp.setEnabled(enabled);
        }

        private ResultActions signInWithGoogle(MockHttpSession session, String email, boolean registration)
            throws Exception {

            return signIn(session, "google", email, registration);
        }

        @ComponentScan(
            basePackages = {
                "com.bytechef.ee.platform.user.facade", "com.bytechef.ee.platform.user.service",
                "com.bytechef.ee.security.sso", "com.bytechef.ee.tenant.repository", "com.bytechef.ee.tenant.service",
                "com.bytechef.encryption", "com.bytechef.platform.user.callback", "com.bytechef.platform.user.facade",
                "com.bytechef.platform.user.service", "com.bytechef.platform.user.webhook",
                "com.bytechef.security.config", "com.bytechef.security.web.oauth2"
            },
            excludeFilters = @Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class))
        @Configuration
        @EnableAutoConfiguration
        @EnableConfigurationProperties(ApplicationProperties.class)
        @Import({
            AuditingJdbcConfiguration.class, CacheConfiguration.class, LiquibaseConfiguration.class,
            PostgreSQLContainerConfiguration.class, UserAuthorizeHttpRequestContributor.class
        })
        static class GoogleSignInTestConfiguration extends AbstractJdbcConfiguration {

            @Bean
            static BeanPostProcessor clientRegistrationBeanPostProcessor(
                TestIdentityProviderServer testIdentityProviderServer) {

                return new BeanPostProcessor() {

                    @Override
                    public Object postProcessAfterInitialization(Object bean, String beanName) {
                        if (bean instanceof InMemoryClientRegistrationRepository clientRegistrationRepository) {
                            return new InMemoryClientRegistrationRepository(
                                redirect(
                                    clientRegistrationRepository.findByRegistrationId("google"),
                                    testIdentityProviderServer.getIssuer()));
                        }

                        return bean;
                    }
                };
            }

            @Bean
            DataSource dataSource(JdbcConnectionDetails jdbcConnectionDetails) {
                HikariDataSource hikariDataSource = new HikariDataSource();

                hikariDataSource.setJdbcUrl(jdbcConnectionDetails.getJdbcUrl());
                hikariDataSource.setPassword(jdbcConnectionDetails.getPassword());
                hikariDataSource.setUsername(jdbcConnectionDetails.getUsername());

                return new BaseDataSource(hikariDataSource) {};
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
            static TestIdentityProviderServer testIdentityProviderServer()
                throws GeneralSecurityException, IOException {

                return new TestIdentityProviderServer();
            }

            private static ClientRegistration redirect(ClientRegistration clientRegistration, String issuer) {
                return ClientRegistration.withClientRegistration(clientRegistration)
                    .issuerUri(issuer)
                    .jwkSetUri(issuer + "/jwks")
                    .tokenUri(issuer + "/token")
                    .userInfoUri(null)
                    .build();
            }

            @RestController
            static class WhoAmIController {

                @GetMapping(WHO_AM_I_PATH)
                String whoAmI() {
                    return SecurityUtils.fetchCurrentUserLogin()
                        .orElse("nobody") + " admin=" +
                        SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN);
                }
            }
        }
    }

    @Nested
    @TestPropertySource(properties = "bytechef.security.sso.enabled=false")
    class WithoutCompanySso extends GoogleSignIn {
    }

    @Nested
    @TestPropertySource(properties = "bytechef.security.sso.enabled=true")
    class WithCompanySso extends GoogleSignIn {

        @Autowired
        private IdentityProviderService identityProviderService;

        @Test
        void testRegistrationParameterDoesNotChangeACompanySignIn() throws Exception {
            String tenantId = tenantService.createTenant();

            IdentityProvider identityProvider = new IdentityProvider();

            identityProvider.setAutoProvision(false);
            identityProvider.setClientId(TestIdentityProviderServer.CLIENT_ID);
            identityProvider.setClientSecret("client-secret");
            identityProvider.setDefaultAuthority(AuthorityConstants.USER);
            identityProvider.setDomains(Set.of(new IdentityProviderDomain("example.com")));
            identityProvider.setEnabled(true);
            identityProvider.setIssuerUri(testIdentityProviderServer.getIssuer());
            identityProvider.setName("Test");
            identityProvider.setScopes("openid,email");
            identityProvider.setType("OIDC");

            IdentityProvider createdIdentityProvider = TenantContext.callWithTenantId(
                tenantId, () -> identityProviderService.create(identityProvider));

            String registrationId = "sso-" + tenantId + "-" + createdIdentityProvider.getId();

            saveMember(tenantId, "member@example.com");

            signIn(new MockHttpSession(), registrationId, "member@example.com", true)
                .andExpect(redirectedUrl("/oauth2/redirect"));

            signIn(new MockHttpSession(), registrationId, "subject-2", EMAIL, true)
                .andExpect(redirectedUrl("/login?error=oauth2"));

            assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
            assertThat(getUsers(tenantId)).extracting(User::getEmail, User::getPassword)
                .containsExactly(tuple("member@example.com", PASSWORD_HASH));
        }
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.repository.IdentityProviderRepository;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.security.sso.config.TestIdentityProviderServer.SamlAssertion;
import com.bytechef.ee.tenant.service.MultiTenantService;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jdbc.config.AuditingJdbcConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.web.security.config.UserAuthorizeHttpRequestContributor;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.sql.BaseDataSource;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.MultiValueMap;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc
@SpringBootTest(
    classes = SsoMultiTenantSignInIntTest.SsoMultiTenantSignInIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee",
        "bytechef.security.content-security-policy=default-src 'self'",
        "bytechef.security.remember-me.key=sso-multi-tenant-sign-in-int-test",
        "bytechef.security.social-login.enabled=false",
        "bytechef.security.sso.enabled=true",
        "bytechef.tenant.mode=multi",
        "spring.liquibase.contexts=user"
    })
class SsoMultiTenantSignInIntTest {

    private static final String FIRST_TENANT_ID = "000001";
    private static final String SECOND_TENANT_ID = "000002";
    private static final List<String> TENANT_IDS = List.of(FIRST_TENANT_ID, SECOND_TENANT_ID);

    @MockitoBean
    private AuthenticationFailureHandler authenticationFailureHandler;

    @MockitoBean
    private AuthenticationSuccessHandler authenticationSuccessHandler;

    @MockitoBean(name = "corsConfigurationSource")
    private CorsConfigurationSource corsConfigurationSource;

    @Autowired
    private IdentityProviderRepository identityProviderRepository;

    @Autowired
    private IdentityProviderService identityProviderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MultiTenantService multiTenantService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @MockitoBean
    private RememberMeServices rememberMeServices;

    private TestIdentityProviderServer testIdentityProviderServer;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private UserRegistrationFacade userRegistrationFacade;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @BeforeEach
    void beforeEach() throws Exception {
        testIdentityProviderServer = new TestIdentityProviderServer();

        TENANT_IDS.forEach(multiTenantService::createTenant);

        multiTenantService.loadChangelog(TENANT_IDS, null);
    }

    @AfterEach
    void afterEach() {
        verifyNoInteractions(userRegistrationFacade);

        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);

        testIdentityProviderServer.close();

        TENANT_IDS.forEach(multiTenantService::deleteTenant);

        identityProviderRepository.deleteAll();
        userRepository.deleteAll();
    }

    @ParameterizedTest
    @EnumSource
    void testProvidersWithTheSameIdSignInTheUsersOfTheirOwnTenant(Protocol protocol) throws Exception {
        long firstIdentityProviderId = createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);
        long secondIdentityProviderId = createIdentityProvider(SECOND_TENANT_ID, protocol, "example.org", false);

        assertThat(firstIdentityProviderId).isEqualTo(secondIdentityProviderId);

        for (int i = 0; i < 2; i++) {
            assertSignedIn(
                signIn(protocol, FIRST_TENANT_ID, firstIdentityProviderId, "someone@example.com"), FIRST_TENANT_ID);
            assertSignedIn(
                signIn(protocol, SECOND_TENANT_ID, secondIdentityProviderId, "someone@example.org"),
                SECOND_TENANT_ID);
        }

        assertThat(getUsers(FIRST_TENANT_ID))
            .extracting(User::getEmail, User::getAuthProvider)
            .containsExactly(tuple("someone@example.com", protocol.authProviderPrefix + firstIdentityProviderId));
        assertThat(getUsers(SECOND_TENANT_ID))
            .extracting(User::getEmail, User::getAuthProvider)
            .containsExactly(tuple("someone@example.org", protocol.authProviderPrefix + secondIdentityProviderId));
        assertThat(userRepository.findAll()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource
    void testExistingUserOfTheTenantIsLinked(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);

        saveUser(FIRST_TENANT_ID, "jane", "jane@example.com");

        assertSignedIn(signIn(protocol, FIRST_TENANT_ID, identityProviderId, "jane@example.com"), FIRST_TENANT_ID);

        assertThat(getUsers(FIRST_TENANT_ID))
            .extracting(User::getLogin, User::getAuthProvider)
            .containsExactly(tuple("jane", protocol.authProviderPrefix + identityProviderId));
    }

    @Test
    void testExistingUserIsLinkedByAProviderWithoutTheOpenidScope() {
        saveUser(FIRST_TENANT_ID, "jane", "jane@example.com");

        callInTenant(
            FIRST_TENANT_ID, () -> userService.findOrCreateSocialUser(
                "jane@example.com", "Jane", "Doe", null, "SSO-000001-1", "subject", false, AuthorityConstants.ADMIN,
                null));

        assertThat(getUsers(FIRST_TENANT_ID))
            .extracting(User::getAuthProvider, User::getPassword)
            .containsExactly(tuple("SSO-000001-1", "x".repeat(60)));
    }

    @ParameterizedTest
    @EnumSource
    void testInvitedUserOfTheTenantIsActivated(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);

        saveInactiveUser(FIRST_TENANT_ID, "jane@example.com", "activation-key");

        assertSignedIn(signIn(protocol, FIRST_TENANT_ID, identityProviderId, "jane@example.com"), FIRST_TENANT_ID);

        assertThat(getUsers(FIRST_TENANT_ID))
            .extracting(User::isActivated)
            .containsExactly(true);
    }

    @ParameterizedTest
    @EnumSource
    void testDeactivatedUserOfTheTenantIsRefused(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);

        saveInactiveUser(FIRST_TENANT_ID, "jane@example.com", null);

        signIn(protocol, FIRST_TENANT_ID, identityProviderId, "jane@example.com")
            .andExpect(redirectedUrl(protocol.failureUrl));

        assertThat(getUsers(FIRST_TENANT_ID))
            .extracting(User::isActivated)
            .containsExactly(false);
    }

    @ParameterizedTest
    @EnumSource
    void testEmailOfAnotherTenantIsRefused(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);

        saveUser(SECOND_TENANT_ID, "jane", "jane@example.com");

        signIn(protocol, FIRST_TENANT_ID, identityProviderId, "Jane@EXAMPLE.com")
            .andExpect(redirectedUrl(protocol.failureUrl));

        assertThat(getUsers(FIRST_TENANT_ID)).isEmpty();
        assertThat(getUsers(SECOND_TENANT_ID))
            .extracting(User::getAuthProvider)
            .containsExactly("LOCAL");
    }

    @ParameterizedTest
    @EnumSource
    void testConcurrentFirstSignInsInTwoTenantsCreateOneUser(Protocol protocol) throws Exception {
        String email = "someone@example.com";
        long identityProviderId = createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<ResultActions> future = callInTenant(
                SECOND_TENANT_ID, () -> transactionTemplate.execute(transactionStatus -> {
                    userService.findOrCreateSocialUser(
                        email, "Some", "One", null, "SSO-9", "subject", true, AuthorityConstants.USER, 9L);

                    Future<ResultActions> signInFuture = executorService.submit(
                        () -> signIn(protocol, FIRST_TENANT_ID, identityProviderId, email));

                    await().atMost(Duration.ofSeconds(60))
                        .until(() -> signInFuture.isDone() || isWaitingForAdvisoryLock());

                    return signInFuture;
                }));

            ResultActions resultActions = future.get(60, TimeUnit.SECONDS);

            resultActions.andExpect(redirectedUrl(protocol.failureUrl));
        }

        assertThat(getUsers(FIRST_TENANT_ID)).isEmpty();
        assertThat(getUsers(SECOND_TENANT_ID)).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource
    void testAddressWithoutAKnownTenantIsRefused(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);

        createIdentityProvider(TenantContext.DEFAULT_TENANT_ID, protocol, "example.net", false);

        for (String tenantPart : List.of("", "000009-", "public-", "000002-")) {
            String registrationId = protocol.registrationIdPrefix + tenantPart + identityProviderId;

            MvcResult mvcResult = mockMvc.perform(get(protocol.signInPath + registrationId))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getRedirectedUrl()).isIn(null, protocol.failureUrl);
        }
    }

    @Test
    void testSamlResponsePostedToAnotherTenantSignsInToTheTenantOfTheRequest() throws Exception {
        long firstIdentityProviderId = createIdentityProvider(FIRST_TENANT_ID, Protocol.SAML, "example.com", false);
        long secondIdentityProviderId = createIdentityProvider(SECOND_TENANT_ID, Protocol.SAML, "example.com", false);

        MvcResult mvcResult = startSignIn(
            Protocol.SAML, FIRST_TENANT_ID, firstIdentityProviderId, new MockHttpSession());

        assertSignedIn(
            postSamlResponse(
                SECOND_TENANT_ID, secondIdentityProviderId, "someone@example.com", mvcResult, mvcResult,
                new MockHttpSession()),
            FIRST_TENANT_ID);

        assertThat(getUsers(FIRST_TENANT_ID)).hasSize(1);
        assertThat(getUsers(SECOND_TENANT_ID)).isEmpty();
    }

    @Test
    void testSamlResponseWithTheRelayStateOfAnotherTenantIsRefused() throws Exception {
        long firstIdentityProviderId = createIdentityProvider(FIRST_TENANT_ID, Protocol.SAML, "example.com", false);
        long secondIdentityProviderId = createIdentityProvider(SECOND_TENANT_ID, Protocol.SAML, "example.com", false);

        MvcResult firstMvcResult = startSignIn(
            Protocol.SAML, FIRST_TENANT_ID, firstIdentityProviderId, new MockHttpSession());
        MvcResult secondMvcResult = startSignIn(
            Protocol.SAML, SECOND_TENANT_ID, secondIdentityProviderId, new MockHttpSession());

        postSamlResponse(
            SECOND_TENANT_ID, secondIdentityProviderId, "someone@example.com", firstMvcResult, secondMvcResult,
            new MockHttpSession())
                .andExpect(redirectedUrl("/login?error=saml"));

        assertThat(getUsers(FIRST_TENANT_ID)).isEmpty();
        assertThat(getUsers(SECOND_TENANT_ID)).isEmpty();
    }

    @Test
    void testServiceProviderMetadataCarriesTheTenant() throws Exception {
        long identityProviderId = createIdentityProvider(SECOND_TENANT_ID, Protocol.SAML, "example.com", false);
        String registrationId = "saml-" + SECOND_TENANT_ID + "-" + identityProviderId;

        MvcResult mvcResult = mockMvc.perform(get("/saml2/metadata/" + registrationId))
            .andExpect(status().isOk())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getContentAsString())
            .contains("/saml2/metadata/" + registrationId + "\"", "/login/saml2/sso/" + registrationId + "\"");
    }

    @ParameterizedTest
    @EnumSource
    void testDiscoveryUsesTheTenantOfTheUser(Protocol protocol) throws Exception {
        createIdentityProvider(FIRST_TENANT_ID, protocol, "example.com", false);

        long identityProviderId = createIdentityProvider(SECOND_TENANT_ID, protocol, "example.com", false);

        saveUser(SECOND_TENANT_ID, "jane", "jane@example.com");

        discover("jane@example.com")
            .andExpect(
                jsonPath("$.redirectUrl").value(
                    protocol.signInPath + protocol.registrationIdPrefix + SECOND_TENANT_ID + "-" +
                        identityProviderId));

        discover(" Jane@Example.com ").andExpect(jsonPath("$.redirectUrl").isNotEmpty());
        discover("unknown@example.com").andExpect(jsonPath("$.redirectUrl").isEmpty());

        saveUser(FIRST_TENANT_ID, "jane", "jane@example.com");

        discover("jane@example.com").andExpect(jsonPath("$.redirectUrl").isEmpty());
    }

    @Test
    void testDiscoveryByNameFindsNothing() throws Exception {
        createIdentityProvider(FIRST_TENANT_ID, Protocol.OIDC, "example.com", false);
        createIdentityProvider(TenantContext.DEFAULT_TENANT_ID, Protocol.OIDC, "example.com", false);

        mockMvc.perform(get("/api/sso/discover-by-name").param("company", "Test"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.redirectUrl").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "jane@example.com", "Jane@Example.com", " jane@example.com ", "jane", " JANE "
    })
    void testPasswordSignInIsBlockedOnlyInTheTenantThatEnforcesSso(String username) throws Exception {
        createIdentityProvider(FIRST_TENANT_ID, Protocol.OIDC, "example.com", true);

        saveUser(FIRST_TENANT_ID, "jane", "jane@example.com");
        saveUser(SECOND_TENANT_ID, "john", "john@example.com");

        signInWithPassword(username).andExpect(status().isForbidden());
        signInWithPassword("john@example.com").andExpect(status().isOk());
        signInWithPassword("john").andExpect(status().isOk());
        signInWithPassword("unknown@example.com").andExpect(status().isOk());
    }

    private void assertSignedIn(ResultActions resultActions, String tenantId) throws Exception {
        MvcResult mvcResult = resultActions.andExpect(redirectedUrl("/oauth2/redirect"))
            .andReturn();

        MockHttpSession session = (MockHttpSession) Objects.requireNonNull(
            mvcResult.getRequest()
                .getSession(false));

        assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(tenantId);
    }

    private static <V> V callInTenant(String tenantId, Callable<V> callable) {
        return TenantContext.callWithTenantId(tenantId, callable);
    }

    private long createIdentityProvider(String tenantId, Protocol protocol, String domain, boolean enforced) {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setAutoProvision(true);
        identityProvider.setDefaultAuthority(AuthorityConstants.USER);
        identityProvider.setDomains(Set.of(new IdentityProviderDomain(domain)));
        identityProvider.setEnabled(true);
        identityProvider.setEnforced(enforced);
        identityProvider.setName("Test");
        identityProvider.setType(protocol.name());

        if (protocol == Protocol.OIDC) {
            identityProvider.setClientId(TestIdentityProviderServer.CLIENT_ID);
            identityProvider.setClientSecret("client-secret");
            identityProvider.setIssuerUri(testIdentityProviderServer.getIssuer());
            identityProvider.setScopes("openid,email");
        } else {
            identityProvider.setMetadataUri(testIdentityProviderServer.getMetadataUri());
        }

        IdentityProvider createdIdentityProvider = callInTenant(
            tenantId, () -> identityProviderService.create(identityProvider));

        return Objects.requireNonNull(createdIdentityProvider.getId());
    }

    private ResultActions discover(String email) throws Exception {
        return mockMvc.perform(
            post("/api/sso/discover").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    private static @Nullable String getQueryParam(MvcResult mvcResult, String name) {
        String redirectedUrl = Objects.requireNonNull(
            mvcResult.getResponse()
                .getRedirectedUrl());

        UriComponents uriComponents = UriComponentsBuilder.fromUri(URI.create(redirectedUrl))
            .build();

        MultiValueMap<String, String> queryParams = uriComponents.getQueryParams();

        String value = queryParams.getFirst(name);

        return value == null ? null : UriUtils.decode(value, "UTF-8");
    }

    private List<User> getUsers(String tenantId) {
        return callInTenant(tenantId, () -> List.copyOf(userRepository.findAll()));
    }

    private boolean isWaitingForAdvisoryLock() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted", Integer.class);

        return count != null && count > 0;
    }

    private ResultActions postSamlResponse(
        String tenantId, long identityProviderId, String email, MvcResult requestMvcResult,
        MvcResult relayStateMvcResult, MockHttpSession session) throws Exception {

        String samlResponse = testIdentityProviderServer.createSamlResponse(
            getQueryParam(requestMvcResult, "SAMLRequest"), new SamlAssertion("subject", email, "Given", null));

        return mockMvc.perform(
            post("/login/saml2/sso/saml-" + tenantId + "-" + identityProviderId).session(session)
                .param("RelayState", getQueryParam(relayStateMvcResult, "RelayState"))
                .param("SAMLResponse", samlResponse));
    }

    private void saveInactiveUser(String tenantId, String email, @Nullable String activationKey) {
        User user = new User();

        user.setActivated(false);
        user.setActivationKey(activationKey);
        user.setEmail(email);
        user.setLogin(email);
        user.setPassword("x".repeat(60));

        callInTenant(tenantId, () -> userRepository.save(user));
    }

    private void saveUser(String tenantId, String login, String email) {
        User user = new User();

        user.setActivated(true);
        user.setEmail(email);
        user.setLogin(login);
        user.setPassword("x".repeat(60));

        callInTenant(tenantId, () -> userRepository.save(user));
    }

    private ResultActions signIn(Protocol protocol, String tenantId, long identityProviderId, String email)
        throws Exception {

        MockHttpSession session = new MockHttpSession();

        MvcResult mvcResult = startSignIn(protocol, tenantId, identityProviderId, session);

        if (protocol == Protocol.SAML) {
            return postSamlResponse(tenantId, identityProviderId, email, mvcResult, mvcResult, session);
        }

        testIdentityProviderServer.issueIdToken(getQueryParam(mvcResult, "nonce"), "subject", email, Map.of());

        return mockMvc.perform(
            get("/login/oauth2/code/sso-" + tenantId + "-" + identityProviderId).session(session)
                .param("code", "code")
                .param("state", getQueryParam(mvcResult, "state")));
    }

    private ResultActions signInWithPassword(String username) throws Exception {
        return mockMvc.perform(
            post("/api/authentication").with(csrf())
                .param("password", "password")
                .param("username", username));
    }

    private MvcResult startSignIn(
        Protocol protocol, String tenantId, long identityProviderId, MockHttpSession session) throws Exception {

        return mockMvc.perform(
            get(protocol.signInPath + protocol.registrationIdPrefix + tenantId + "-" + identityProviderId)
                .session(session))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    }

    enum Protocol {

        OIDC("SSO-", "/login?error=oauth2", "sso-", "/oauth2/authorization/"),
        SAML("SAML-", "/login?error=saml", "saml-", "/saml2/authenticate/");

        private final String authProviderPrefix;
        private final String failureUrl;
        private final String registrationIdPrefix;
        private final String signInPath;

        Protocol(String authProviderPrefix, String failureUrl, String registrationIdPrefix, String signInPath) {
            this.authProviderPrefix = authProviderPrefix;
            this.failureUrl = failureUrl;
            this.registrationIdPrefix = registrationIdPrefix;
            this.signInPath = signInPath;
        }
    }

    @ComponentScan(
        basePackages = {
            "com.bytechef.ee.platform.user.facade", "com.bytechef.ee.platform.user.service",
            "com.bytechef.ee.security.sso",
            "com.bytechef.ee.tenant.repository",
            "com.bytechef.ee.tenant.service", "com.bytechef.encryption", "com.bytechef.platform.user.callback",
            "com.bytechef.platform.user.service", "com.bytechef.security.config", "com.bytechef.security.web.oauth2"
        },
        excludeFilters = @Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class))
    @Configuration
    @EnableAutoConfiguration
    @EnableConfigurationProperties(ApplicationProperties.class)
    @Import({
        AuditingJdbcConfiguration.class, CacheConfiguration.class, LiquibaseConfiguration.class,
        PostgreSQLContainerConfiguration.class, UserAuthorizeHttpRequestContributor.class
    })
    static class SsoMultiTenantSignInIntTestConfiguration extends AbstractJdbcConfiguration {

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
    }
}

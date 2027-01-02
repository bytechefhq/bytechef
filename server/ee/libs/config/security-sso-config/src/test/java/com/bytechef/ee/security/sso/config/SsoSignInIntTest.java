/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.repository.IdentityProviderRepository;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.security.sso.config.TestIdentityProviderServer.SamlAssertion;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jdbc.config.AuditingJdbcConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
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
@AutoConfigureMockMvc
@SpringBootTest(
    classes = SsoSignInIntTest.SsoSignInIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee",
        "bytechef.security.content-security-policy=default-src 'self'",
        "bytechef.security.remember-me.key=sso-sign-in-int-test",
        "bytechef.security.social-login.enabled=false",
        "bytechef.security.sso.enabled=true",
        "bytechef.tenant.mode=single",
        "spring.liquibase.contexts=user"
    })
class SsoSignInIntTest {

    private static final String EMAIL = "someone@example.com";
    private static final String LOGIN = "someone";
    private static final String SUBJECT = "subject";
    private static final String TRANSIENT_NAME_ID_FORMAT =
        "urn:oasis:names:tc:SAML:2.0:nameid-format:transient";
    private static final String WHO_AM_I_PATH = "/api/platform/internal/who-am-i";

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
    private MockMvc mockMvc;

    @MockitoBean
    private RememberMeServices rememberMeServices;

    private TestIdentityProviderServer testIdentityProviderServer;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void beforeEach() throws Exception {
        testIdentityProviderServer = new TestIdentityProviderServer();
    }

    @AfterEach
    void afterEach() {
        testIdentityProviderServer.close();

        identityProviderRepository.deleteAll();
        userRepository.deleteAll();
    }

    @ParameterizedTest
    @EnumSource
    void testExistingUserIsLinkedToTheProvider(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");
        long userId = saveUser(LOGIN, EMAIL, true, null);

        assertSignedIn(signIn(protocol, identityProviderId, SUBJECT, "Someone@EXAMPLE.com"), LOGIN);

        User user = getUser(userId);

        assertThat(user.getAuthProvider()).isEqualTo(protocol.authProviderPrefix + identityProviderId);
        assertThat(user.getProviderId()).isEqualTo(SUBJECT);
    }

    @ParameterizedTest
    @CsvSource({
        "OIDC,false", "OIDC,true", "SAML,false", "SAML,true"
    })
    void testDeactivatedUserIsRefusedWithoutAChange(Protocol protocol, boolean linked) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");
        long userId = saveUser(LOGIN, EMAIL, false, null);

        if (linked) {
            link(userId, protocol.authProviderPrefix + identityProviderId);
        }

        User storedUser = getUser(userId);

        assertRefused(protocol, signIn(protocol, identityProviderId, SUBJECT, EMAIL));

        User user = getUser(userId);

        assertThat(user.isActivated()).isFalse();
        assertThat(user.getAuthProvider()).isEqualTo(storedUser.getAuthProvider());
        assertThat(user.getFirstName()).isEqualTo("Stored");
    }

    @ParameterizedTest
    @EnumSource
    void testDeactivationEndsTheSession(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");
        long userId = saveUser(LOGIN, EMAIL, true, null);

        MvcResult mvcResult = signIn(protocol, identityProviderId, SUBJECT, EMAIL)
            .andExpect(redirectedUrl("/oauth2/redirect"))
            .andReturn();

        MockHttpSession session = (MockHttpSession) Objects.requireNonNull(
            mvcResult.getRequest()
                .getSession(false));

        mockMvc.perform(get(WHO_AM_I_PATH).session(session))
            .andExpect(status().isOk());

        User user = getUser(userId);

        user.setActivated(false);

        userRepository.save(user);

        mockMvc.perform(get(WHO_AM_I_PATH).session(session))
            .andExpect(status().isUnauthorized());

        assertThat(session.isInvalid()).isTrue();
    }

    @ParameterizedTest
    @EnumSource
    void testInvitedUserIsActivated(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");
        long userId = saveUser(LOGIN, EMAIL, false, "activation-key");

        assertSignedIn(signIn(protocol, identityProviderId, SUBJECT, EMAIL), LOGIN);

        User user = getUser(userId);

        assertThat(user.isActivated()).isTrue();
        assertThat(user.getActivationKey()).isNull();
    }

    @ParameterizedTest
    @EnumSource
    void testLinkedUserIsSignedInWhenTheAssertedEmailBelongsToAnotherUser(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");
        long userId = saveUser(LOGIN, EMAIL, true, null);

        saveUser("other", "other@example.com", true, null);
        link(userId, protocol.authProviderPrefix + identityProviderId);

        assertSignedIn(signIn(protocol, identityProviderId, SUBJECT, "other@example.com"), LOGIN);

        Mockito.verify(rememberMeServices)
            .loginSuccess(any(), any(), Mockito.argThat(authentication -> LOGIN.equals(authentication.getName())));
        Mockito.verify(rememberMeServices, Mockito.never())
            .loginSuccess(any(), any(), Mockito.argThat(authentication -> !LOGIN.equals(authentication.getName())));
    }

    @Test
    void testSamlNameIdIsNeverLookedUpAsALogin() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");

        saveUser(LOGIN, EMAIL, true, null);

        assertRefused(Protocol.SAML, signInWithSaml(identityProviderId, new SamlAssertion(LOGIN, null, "Given", null)));

        assertThat(userRepository.findAll()).hasSize(1);
    }

    @Test
    void testSamlNameIdIsUsedAsTheEmailWhenItIsOne() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");

        saveUser(LOGIN, EMAIL, true, null);

        assertSignedIn(
            signInWithSaml(identityProviderId, new SamlAssertion(EMAIL, null, "Given", null)), LOGIN);
    }

    @ParameterizedTest
    @CsvSource({
        "OIDC,someone@other.com", "OIDC,someone@sub.example.com", "OIDC,someone@example.com@other.com",
        "OIDC,@example.com", "OIDC,example.com", "SAML,someone@other.com", "SAML,someone@sub.example.com",
        "SAML,someone@example.com@other.com", "SAML,@example.com", "SAML,example.com"
    })
    void testEmailOutsideTheDomainsOfTheProviderIsRefused(Protocol protocol, String email) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");

        saveUser(LOGIN, email, true, null);

        assertRefused(protocol, signIn(protocol, identityProviderId, SUBJECT, email));
        assertThat(userRepository.findAll()).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource
    void testProviderWithoutDomainsLetsNobodyIn(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(protocol);

        assertRefused(protocol, signIn(protocol, identityProviderId, SUBJECT, EMAIL));
        assertThat(userRepository.findAll()).isEmpty();
    }

    @Test
    void testUnverifiedOidcEmailIsRefused() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.OIDC, "example.com");

        assertRefused(
            Protocol.OIDC, signInWithOidc(identityProviderId, SUBJECT, EMAIL, Map.of("email_verified", false)));
        assertRefused(
            Protocol.OIDC, signInWithOidc(identityProviderId, SUBJECT, EMAIL, Map.of("email_verified", "false")));
        assertThat(userRepository.findAll()).isEmpty();
        assertSignedIn(
            signInWithOidc(identityProviderId, SUBJECT, EMAIL, Map.of("email_verified", true)), EMAIL);
    }

    @ParameterizedTest
    @EnumSource
    void testTwoProvidersWithTheSameSubjectSignTwoUsersIn(Protocol protocol) throws Exception {
        long firstIdentityProviderId = createIdentityProvider(protocol, "example.com");
        long secondIdentityProviderId = createIdentityProvider(protocol, "example.org");

        for (int i = 0; i < 2; i++) {
            assertSignedIn(signIn(protocol, firstIdentityProviderId, SUBJECT, EMAIL), EMAIL);
            assertSignedIn(
                signIn(protocol, secondIdentityProviderId, SUBJECT, "someone@example.org"), "someone@example.org");
        }

        assertThat(userRepository.findAll())
            .extracting(User::getAuthProvider)
            .containsExactlyInAnyOrder(
                protocol.authProviderPrefix + firstIdentityProviderId,
                protocol.authProviderPrefix + secondIdentityProviderId);
    }

    @ParameterizedTest
    @EnumSource
    void testUserLinkedBeforeProvidersWereDistinctIsRelinkedByEmail(Protocol protocol) throws Exception {
        long firstIdentityProviderId = createIdentityProvider(protocol, "example.com");
        long secondIdentityProviderId = createIdentityProvider(protocol, "example.org");
        long userId = saveUser(LOGIN, EMAIL, true, null);

        link(userId, protocol == Protocol.OIDC ? "SSO" : "SAML");

        assertSignedIn(
            signIn(protocol, secondIdentityProviderId, SUBJECT, "someone@example.org"), "someone@example.org");
        assertSignedIn(signIn(protocol, firstIdentityProviderId, SUBJECT, EMAIL), LOGIN);

        User user = getUser(userId);

        assertThat(user.getAuthProvider()).isEqualTo(protocol.authProviderPrefix + firstIdentityProviderId);
        assertThat(userRepository.findAll()).hasSize(2);
    }

    @ParameterizedTest
    @EnumSource
    void testNameLongerThanItsColumnIsRefused(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");
        String givenName = "x".repeat(60);

        ResultActions resultActions = protocol == Protocol.OIDC
            ? signInWithOidc(identityProviderId, SUBJECT, EMAIL, Map.of("given_name", givenName))
            : signInWithSaml(identityProviderId, new SamlAssertion(SUBJECT, EMAIL, givenName, null));

        assertRefused(protocol, resultActions);
    }

    @ParameterizedTest
    @EnumSource
    void testFailureAfterTheAuthenticationEndsTheSession(Protocol protocol) throws Exception {
        long identityProviderId = createIdentityProvider(protocol, "example.com");

        doThrow(new IllegalArgumentException("failure")).when(rememberMeServices)
            .loginSuccess(any(), any(), any());

        assertRefused(protocol, signIn(protocol, identityProviderId, SUBJECT, EMAIL));
    }

    @Test
    void testOidcSignInOfAnythingButAnOidcProviderIsRefused() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");

        for (String registrationId : List.of("sso-" + identityProviderId, "sso-0", "sso-x", "sso-", "unknown")) {
            mockMvc.perform(get("/oauth2/authorization/" + registrationId))
                .andExpect(redirectedUrl("/login?error=oauth2"));
            mockMvc.perform(
                get("/login/oauth2/code/" + registrationId).param("code", "code")
                    .param("state", "state"))
                .andExpect(redirectedUrl("/login?error=oauth2"));
        }
    }

    @Test
    void testSamlSignInOfAnythingButASamlProviderIsRefused() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.OIDC, "example.com");

        for (String registrationId : List.of("saml-" + identityProviderId, "saml-0", "saml-x", "saml-", "unknown")) {
            mockMvc.perform(get("/saml2/authenticate/" + registrationId))
                .andExpect(redirectedUrl(null))
                .andExpect(forwardedUrl("/index.html"));
            mockMvc.perform(get("/saml2/metadata/" + registrationId))
                .andExpect(status().is4xxClientError());
        }
    }

    @Test
    void testTamperedSamlResponseIsRefused() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");

        saveUser(LOGIN, EMAIL, true, null);

        SamlRequest samlRequest = startSamlSignIn(identityProviderId);

        String samlResponse = testIdentityProviderServer.createTamperedSamlResponse(
            samlRequest.samlRequest(), new SamlAssertion(SUBJECT, "other@example.com", "Given", null), EMAIL);

        assertRefused(Protocol.SAML, postSamlResponse(identityProviderId, samlRequest, samlResponse));
    }

    @Test
    void testUnsignedSamlResponseIsRefused() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");
        SamlRequest samlRequest = startSamlSignIn(identityProviderId);

        String samlResponse = testIdentityProviderServer.createUnsignedSamlResponse(
            samlRequest.samlRequest(), new SamlAssertion(SUBJECT, EMAIL, "Given", null));

        assertRefused(Protocol.SAML, postSamlResponse(identityProviderId, samlRequest, samlResponse));
    }

    @Test
    void testSamlResponseForAnotherAudienceIsRefused() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");

        assertRefused(
            Protocol.SAML,
            signInWithSaml(identityProviderId, new SamlAssertion(SUBJECT, EMAIL, "Given", "https://other.example")));
    }

    @Test
    void testSamlResponsePostedWithoutTheSessionCookieSignsIn() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");
        SamlRequest samlRequest = startSamlSignIn(identityProviderId);

        String samlResponse = testIdentityProviderServer.createSamlResponse(samlRequest.samlRequest(), SUBJECT, EMAIL);

        assertSignedIn(postSamlResponse(identityProviderId, samlRequest, samlResponse), EMAIL);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testSamlSigningCertificateIsUsedWhenTheMetadataHasNone(boolean encryptionCertificate) throws Exception {
        if (encryptionCertificate) {
            testIdentityProviderServer.publishMetadataWithOnlyAnEncryptionCertificate();
        } else {
            testIdentityProviderServer.publishMetadataWithoutCertificate();
        }

        long identityProviderId = createSamlIdentityProvider(testIdentityProviderServer.getCertificate(), null);

        assertSignedIn(signIn(Protocol.SAML, identityProviderId, SUBJECT, EMAIL), EMAIL);
    }

    @Test
    void testSamlResponseSignedWithAnotherCertificateIsRefused() throws Exception {
        testIdentityProviderServer.publishMetadataWithoutCertificate();

        long identityProviderId = createSamlIdentityProvider(
            TestIdentityProviderServer.createOtherCertificate(), null);

        assertRefused(Protocol.SAML, signIn(Protocol.SAML, identityProviderId, SUBJECT, EMAIL));
    }

    @Test
    void testSamlCertificateOfTheMetadataWins() throws Exception {
        long identityProviderId = createSamlIdentityProvider(
            TestIdentityProviderServer.createOtherCertificate(), null);

        assertSignedIn(signIn(Protocol.SAML, identityProviderId, SUBJECT, EMAIL), EMAIL);
    }

    @Test
    void testUnreadableSavedSamlCertificateIsIgnored() throws Exception {
        testIdentityProviderServer.publishMetadataWithAnotherDescriptorWithoutCertificate();

        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");

        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(identityProviderId);

        identityProvider.setSigningCertificate("unreadable");

        identityProviderRepository.save(identityProvider);

        mockMvc.perform(get("/saml2/metadata/saml-" + identityProviderId))
            .andExpect(status().isOk());

        assertSignedIn(signIn(Protocol.SAML, identityProviderId, SUBJECT, EMAIL), EMAIL);
    }

    @Test
    void testSamlRequestAsksForTheNameIdFormat() throws Exception {
        long identityProviderId = createSamlIdentityProvider(null, TRANSIENT_NAME_ID_FORMAT);
        long defaultIdentityProviderId = createIdentityProvider(Protocol.SAML, "other.com");

        SamlRequest samlRequest = startSamlSignIn(identityProviderId);
        SamlRequest defaultSamlRequest = startSamlSignIn(defaultIdentityProviderId);

        assertThat(TestIdentityProviderServer.getNameIdFormat(samlRequest.samlRequest()))
            .isEqualTo(TRANSIENT_NAME_ID_FORMAT);
        assertThat(TestIdentityProviderServer.getNameIdFormat(defaultSamlRequest.samlRequest())).isEmpty();
    }

    @Test
    void testUserSignsInAgainWithAnotherTransientNameId() throws Exception {
        long identityProviderId = createSamlIdentityProvider(null, TRANSIENT_NAME_ID_FORMAT);

        assertSignedIn(signIn(Protocol.SAML, identityProviderId, "first-name-id", EMAIL), EMAIL);
        assertSignedIn(signIn(Protocol.SAML, identityProviderId, "second-name-id", EMAIL), EMAIL);

        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    void testSamlResponseIsAcceptedOnlyOnce() throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");
        SamlRequest samlRequest = startSamlSignIn(identityProviderId);

        String samlResponse = testIdentityProviderServer.createSamlResponse(samlRequest.samlRequest(), SUBJECT, EMAIL);

        assertSignedIn(postSamlResponse(identityProviderId, samlRequest, samlResponse), EMAIL);
        assertRefused(Protocol.SAML, postSamlResponse(identityProviderId, samlRequest, samlResponse));
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testSamlResponseWithoutItsRelayStateIsRefused(boolean relayStateOfAnotherSignIn) throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");
        SamlRequest samlRequest = startSamlSignIn(identityProviderId);
        String relayState = relayStateOfAnotherSignIn ? startSamlSignIn(identityProviderId).relayState() : null;

        String samlResponse = testIdentityProviderServer.createSamlResponse(samlRequest.samlRequest(), SUBJECT, EMAIL);

        assertRefused(
            Protocol.SAML,
            postSamlResponse(
                identityProviderId, new SamlRequest(samlRequest.samlRequest(), relayState), samlResponse));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        EMAIL, LOGIN, " SOMEONE ", "unknown@example.com"
    })
    void testPasswordSignInIsBlockedWhenSsoIsEnforced(String username) throws Exception {
        long identityProviderId = createIdentityProvider(Protocol.OIDC, "example.com");

        saveUser(LOGIN, EMAIL, true, null);
        saveUser("other", "other@example.org", true, null);

        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(identityProviderId);

        identityProvider.setEnforced(true);

        identityProviderRepository.save(identityProvider);

        assertThat(getPasswordSignInResponse(username)).contains("requires SSO login");
        assertThat(getPasswordSignInResponse("other")).doesNotContain("requires SSO login");
        assertThat(getPasswordSignInResponse("nobody")).doesNotContain("requires SSO login");
    }

    private void assertRefused(Protocol protocol, ResultActions resultActions) throws Exception {
        MvcResult mvcResult = resultActions.andExpect(
            redirectedUrl(protocol == Protocol.OIDC ? "/login?error=oauth2" : "/login?error=saml"))
            .andReturn();

        MockHttpSession session = (MockHttpSession) mvcResult.getRequest()
            .getSession(false);

        if (session != null && !session.isInvalid()) {
            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isUnauthorized());
        }
    }

    private void assertSignedIn(ResultActions resultActions, String login) throws Exception {
        MvcResult mvcResult = resultActions.andExpect(redirectedUrl("/oauth2/redirect"))
            .andReturn();

        MockHttpSession session = (MockHttpSession) Objects.requireNonNull(
            mvcResult.getRequest()
                .getSession(false));

        mockMvc.perform(get(WHO_AM_I_PATH).session(session))
            .andExpect(status().isOk())
            .andExpect(content().string(login));
    }

    private long createIdentityProvider(Protocol protocol, String... domains) {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setAutoProvision(true);
        identityProvider.setDefaultAuthority(AuthorityConstants.USER);
        identityProvider.setDomains(
            Stream.of(domains)
                .map(IdentityProviderDomain::new)
                .collect(Collectors.toSet()));
        identityProvider.setEnabled(true);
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

        IdentityProvider createdIdentityProvider = identityProviderService.create(identityProvider);

        return Objects.requireNonNull(createdIdentityProvider.getId());
    }

    private long createSamlIdentityProvider(@Nullable String signingCertificate, @Nullable String nameIdFormat) {
        long identityProviderId = createIdentityProvider(Protocol.SAML, "example.com");

        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(identityProviderId);

        identityProvider.setNameIdFormat(nameIdFormat);
        identityProvider.setSigningCertificate(signingCertificate);

        identityProviderService.update(identityProvider);

        return identityProviderId;
    }

    private String getPasswordSignInResponse(String username) throws Exception {
        MvcResult mvcResult = mockMvc.perform(
            post("/api/authentication").with(csrf())
                .param("password", "password")
                .param("username", username))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        return response.getContentAsString();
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

    private User getUser(long userId) {
        return userRepository.findById(userId)
            .orElseThrow();
    }

    private void link(long userId, String authProvider) {
        User user = getUser(userId);

        user.setAuthProvider(authProvider);
        user.setProviderId(SUBJECT);

        userRepository.save(user);
    }

    private ResultActions postSamlResponse(long identityProviderId, SamlRequest samlRequest, String samlResponse)
        throws Exception {

        return postSamlResponse(identityProviderId, samlRequest, samlResponse, new MockHttpSession());
    }

    private ResultActions postSamlResponse(
        long identityProviderId, SamlRequest samlRequest, String samlResponse, MockHttpSession session)
        throws Exception {

        var requestBuilder = post("/login/saml2/sso/saml-" + identityProviderId).session(session)
            .param("SAMLResponse", samlResponse);

        if (samlRequest.relayState() != null) {
            requestBuilder.param("RelayState", samlRequest.relayState());
        }

        return mockMvc.perform(requestBuilder);
    }

    private long saveUser(String login, String email, boolean activated, @Nullable String activationKey) {
        User user = new User();

        user.setActivated(activated);
        user.setActivationKey(activationKey);
        user.setEmail(email);
        user.setFirstName("Stored");
        user.setLogin(login);
        user.setPassword("x".repeat(60));

        User savedUser = userRepository.save(user);

        return Objects.requireNonNull(savedUser.getId());
    }

    private ResultActions signIn(Protocol protocol, long identityProviderId, String subject, String email)
        throws Exception {

        if (protocol == Protocol.OIDC) {
            return signInWithOidc(identityProviderId, subject, email, Map.of());
        }

        return signInWithSaml(identityProviderId, new SamlAssertion(subject, email, "Given", null));
    }

    private ResultActions signInWithOidc(
        long identityProviderId, String subject, String email, Map<String, Object> claims) throws Exception {

        MockHttpSession session = new MockHttpSession();

        MvcResult mvcResult = mockMvc.perform(
            get("/oauth2/authorization/sso-" + identityProviderId).session(session))
            .andExpect(status().is3xxRedirection())
            .andReturn();

        testIdentityProviderServer.issueIdToken(getQueryParam(mvcResult, "nonce"), subject, email, claims);

        return mockMvc.perform(
            get("/login/oauth2/code/sso-" + identityProviderId).session(session)
                .param("code", "code")
                .param("state", getQueryParam(mvcResult, "state")));
    }

    private ResultActions signInWithSaml(long identityProviderId, SamlAssertion samlAssertion) throws Exception {
        MockHttpSession session = new MockHttpSession();

        SamlRequest samlRequest = startSamlSignIn(identityProviderId, session);

        String samlResponse = testIdentityProviderServer.createSamlResponse(samlRequest.samlRequest(), samlAssertion);

        return postSamlResponse(identityProviderId, samlRequest, samlResponse, session);
    }

    private SamlRequest startSamlSignIn(long identityProviderId) throws Exception {
        return startSamlSignIn(identityProviderId, new MockHttpSession());
    }

    private SamlRequest startSamlSignIn(long identityProviderId, MockHttpSession session) throws Exception {
        MvcResult mvcResult = mockMvc.perform(
            get("/saml2/authenticate/saml-" + identityProviderId).session(session))
            .andExpect(status().is3xxRedirection())
            .andReturn();

        return new SamlRequest(
            Objects.requireNonNull(getQueryParam(mvcResult, "SAMLRequest")), getQueryParam(mvcResult, "RelayState"));
    }

    enum Protocol {

        OIDC("SSO-"), SAML("SAML-");

        private final String authProviderPrefix;

        Protocol(String authProviderPrefix) {
            this.authProviderPrefix = authProviderPrefix;
        }
    }

    private record SamlRequest(String samlRequest, @Nullable String relayState) {
    }

    @ComponentScan(
        basePackages = {
            "com.bytechef.ee.platform.user.facade", "com.bytechef.ee.platform.user.service",
            "com.bytechef.ee.security.sso", "com.bytechef.encryption",
            "com.bytechef.platform.user.callback", "com.bytechef.platform.user.service",
            "com.bytechef.security.config", "com.bytechef.security.web.oauth2"
        },
        excludeFilters = @Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class))
    @Configuration
    @EnableAutoConfiguration
    @EnableConfigurationProperties(ApplicationProperties.class)
    @Import({
        AuditingJdbcConfiguration.class, CacheConfiguration.class, LiquibaseConfiguration.class,
        PostgreSQLContainerConfiguration.class
    })
    static class SsoSignInIntTestConfiguration extends AbstractJdbcConfiguration {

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

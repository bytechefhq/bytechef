/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.web.security.config.UserAuthorizeHttpRequestContributor;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.config.SecurityConfiguration;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.test.context.TestPropertySource;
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
class SsoSecurityConfigurationIntTest {

    private static final String EMAIL = "someone@example.com";
    private static final String LOGIN = "someone";
    private static final long OIDC_PROVIDER_ID = 1;
    private static final long SAML_PROVIDER_ID = 2;
    private static final String TENANT_ID = "000003";
    private static final String WHO_AM_I_PATH = "/api/platform/internal/who-am-i";

    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @ImportAutoConfiguration({
        HttpMessageConvertersAutoConfiguration.class, JacksonAutoConfiguration.class, WebMvcAutoConfiguration.class
    })
    @SpringBootTest(
        classes = {
            ApplicationProperties.class, CacheConfiguration.class, RememberMeKey.class, SecurityConfiguration.class,
            UserAuthorizeHttpRequestContributor.class, SsoSignIn.SsoSignInTestConfiguration.class
        },
        properties = {
            "bytechef.edition=ee",
            "bytechef.security.content-security-policy=default-src 'self'",
            "bytechef.security.remember-me.key=sso-security-int-test",
            "bytechef.security.sso.enabled=true"
        })
    abstract static class SsoSignIn {

        private TestIdentityProviderServer testIdentityProviderServer;

        @MockitoBean
        private AuthenticationFailureHandler authenticationFailureHandler;

        @MockitoBean
        private AuthenticationSuccessHandler authenticationSuccessHandler;

        @MockitoBean
        private AuthorityService authorityService;

        @MockitoBean(name = "corsConfigurationSource")
        private CorsConfigurationSource corsConfigurationSource;

        @MockitoBean
        private IdentityProviderService identityProviderService;

        @Autowired
        protected MockMvc mockMvc;

        @MockitoBean
        private PasswordEncoder passwordEncoder;

        @MockitoBean
        private RememberMeServices rememberMeServices;

        @MockitoBean
        private TenantService tenantService;

        @MockitoBean
        private UserRegistrationFacade userRegistrationFacade;

        @MockitoBean
        private UserService userService;

        @BeforeEach
        void beforeEach() throws Exception {
            testIdentityProviderServer = new TestIdentityProviderServer();

            IdentityProvider oidcIdentityProvider = createIdentityProvider(OIDC_PROVIDER_ID, "OIDC");

            oidcIdentityProvider.setClientId(TestIdentityProviderServer.CLIENT_ID);
            oidcIdentityProvider.setIssuerUri(testIdentityProviderServer.getIssuer());

            IdentityProvider samlIdentityProvider = createIdentityProvider(
                SAML_PROVIDER_ID, UserConstants.AUTH_PROVIDER_SAML);

            samlIdentityProvider.setMetadataUri(testIdentityProviderServer.getMetadataUri());

            when(identityProviderService.fetchIdentityProvider(OIDC_PROVIDER_ID))
                .thenReturn(Optional.of(oidcIdentityProvider));
            when(identityProviderService.fetchIdentityProvider(SAML_PROVIDER_ID))
                .thenReturn(Optional.of(samlIdentityProvider));
            when(identityProviderService.getIdentityProvider(OIDC_PROVIDER_ID)).thenReturn(oidcIdentityProvider);
            when(identityProviderService.getIdentityProvider(SAML_PROVIDER_ID)).thenReturn(samlIdentityProvider);
            when(identityProviderService.getDecryptedClientSecret(oidcIdentityProvider)).thenReturn("client-secret");
            when(authorityService.fetchAuthority(1L))
                .thenReturn(Optional.of(createAuthority(1, AuthorityConstants.ADMIN)));
            when(authorityService.fetchAuthority(2L))
                .thenReturn(Optional.of(createAuthority(2, AuthorityConstants.USER)));
            when(userService.isUserActivated(LOGIN)).thenReturn(true);
        }

        @AfterEach
        void afterEach() {
            verifyNoInteractions(userRegistrationFacade);

            testIdentityProviderServer.close();
        }

        @ParameterizedTest
        @CsvSource({
            "false,1,true", "false,2,false", "true,1,true", "true,2,false"
        })
        void testOidcSignInKeepsTheByteChefUserForTheNextRequest(
            boolean multiTenant, long authorityId, boolean admin) throws Exception {

            stubUser(multiTenant, createUser(authorityId, true));

            MockHttpSession session = new MockHttpSession();

            signInWithOidc(multiTenant, session).andExpect(redirectedUrl("/oauth2/redirect"));

            assertSignedIn(session, multiTenant, admin);

            verify(userService).findOrCreateSocialUser(
                eq(EMAIL), any(), any(), any(), eq("SSO-" + OIDC_PROVIDER_ID), eq("subject"), eq(false),
                eq(AuthorityConstants.USER), eq(OIDC_PROVIDER_ID));
        }

        @ParameterizedTest
        @CsvSource({
            "false,1,true", "false,2,false", "true,1,true", "true,2,false"
        })
        void testSamlSignInKeepsTheByteChefUserForTheNextRequest(
            boolean multiTenant, long authorityId, boolean admin) throws Exception {

            stubUser(multiTenant, createUser(authorityId, true));

            MockHttpSession session = new MockHttpSession();

            signInWithSaml(multiTenant, session, "name-id").andExpect(redirectedUrl("/oauth2/redirect"));

            assertSignedIn(session, multiTenant, admin);

            verify(userService).findOrCreateSocialUser(
                eq(EMAIL), any(), any(), any(), eq("SAML-" + SAML_PROVIDER_ID), eq("name-id"), eq(false),
                eq(AuthorityConstants.USER), eq(SAML_PROVIDER_ID));
        }

        @ParameterizedTest
        @ValueSource(booleans = {
            false, true
        })
        void testSamlSignInOfADeactivatedUserIsRejected(boolean multiTenant) throws Exception {
            stubUser(multiTenant, createUser(1, false));

            MockHttpSession session = new MockHttpSession();

            signInWithSaml(multiTenant, session, "name-id").andExpect(redirectedUrl("/login?error=saml"));

            assertThat(session.isInvalid()).isTrue();
        }

        @Test
        void testSamlNameIdIsNeverUsedAsTheByteChefLogin() throws Exception {
            stubUser(false, createUser(2, true));

            MockHttpSession session = new MockHttpSession();

            signInWithSaml(false, session, "admin").andExpect(redirectedUrl("/oauth2/redirect"));

            assertSignedIn(session, false, false);
        }

        @Test
        void testSamlSignInIssuesRememberMeOnlyForTheByteChefLogin() throws Exception {
            stubUser(false, createUser(2, true));

            signInWithSaml(false, new MockHttpSession(), "admin").andExpect(redirectedUrl("/oauth2/redirect"));

            verify(rememberMeServices).loginSuccess(
                any(), any(), argThat(authentication -> LOGIN.equals(authentication.getName())));
            verify(rememberMeServices, never()).loginSuccess(
                any(), any(), argThat(authentication -> !LOGIN.equals(authentication.getName())));
        }

        @Test
        void testServiceProviderMetadataIsServedWithoutSignIn() throws Exception {
            mockMvc.perform(get("/saml2/metadata/saml-" + SAML_PROVIDER_ID))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(
                    content().string(
                        containsString("entityID=\"http://localhost/saml2/metadata/saml-" + SAML_PROVIDER_ID + "\"")))
                .andExpect(
                    content().string(
                        containsString("Location=\"http://localhost/login/saml2/sso/saml-" + SAML_PROVIDER_ID + "\"")));
        }

        @Test
        void testDiscoveryReturnsTheSignInAddressOfTheProvider() throws Exception {
            IdentityProvider identityProvider = createIdentityProvider(
                SAML_PROVIDER_ID, UserConstants.AUTH_PROVIDER_SAML);

            when(identityProviderService.fetchByDomain("example.com")).thenReturn(Optional.of(identityProvider));

            mockMvc.perform(
                post("/api/sso/discover").with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + EMAIL + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redirectUrl").value("/saml2/authenticate/saml-" + SAML_PROVIDER_ID));
        }

        private void assertSignedIn(MockHttpSession session, boolean multiTenant, boolean admin) throws Exception {
            mockMvc.perform(get(WHO_AM_I_PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(LOGIN + " admin=" + admin));

            assertThat(session.getAttribute(TenantConstants.CURRENT_TENANT_ID))
                .isEqualTo(multiTenant ? TENANT_ID : null);
        }

        private static Authority createAuthority(long id, String name) {
            Authority authority = new Authority();

            authority.setId(id);
            authority.setName(name);

            return authority;
        }

        private static IdentityProvider createIdentityProvider(long id, String type) {
            IdentityProvider identityProvider = new IdentityProvider();

            identityProvider.setAutoProvision(false);
            identityProvider.setDomains(Set.of(new IdentityProviderDomain("example.com")));
            identityProvider.setEnabled(true);
            identityProvider.setId(id);
            identityProvider.setName("Test");
            identityProvider.setType(type);

            return identityProvider;
        }

        private static User createUser(long authorityId, boolean activated) {
            User user = new User();

            user.setActivated(activated);
            user.setAuthorities(Set.of(createAuthority(authorityId, "ignored")));
            user.setEmail(EMAIL);
            user.setLogin(LOGIN);

            return user;
        }

        private static MultiValueMap<String, String> getQueryParams(MvcResult mvcResult) {
            MockHttpServletResponse response = mvcResult.getResponse();

            String redirectedUrl = Objects.requireNonNull(response.getRedirectedUrl());

            UriComponents uriComponents = UriComponentsBuilder.fromUri(URI.create(redirectedUrl))
                .build();

            return uriComponents.getQueryParams();
        }

        private static String getRegistrationId(String prefix, boolean multiTenant, long identityProviderId) {
            return prefix + (multiTenant ? TENANT_ID + "-" : "") + identityProviderId;
        }

        private ResultActions signInWithOidc(boolean multiTenant, MockHttpSession session) throws Exception {
            String registrationId = getRegistrationId("sso-", multiTenant, OIDC_PROVIDER_ID);

            MvcResult mvcResult = mockMvc.perform(
                get("/oauth2/authorization/" + registrationId).session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();

            MultiValueMap<String, String> queryParams = getQueryParams(mvcResult);

            testIdentityProviderServer.issueIdToken(decode(queryParams.getFirst("nonce")), "subject", EMAIL);

            return mockMvc.perform(
                get("/login/oauth2/code/" + registrationId).session(session)
                    .param("code", "code")
                    .param("state", decode(queryParams.getFirst("state"))));
        }

        private ResultActions signInWithSaml(boolean multiTenant, MockHttpSession session, String nameId)
            throws Exception {

            String registrationId = getRegistrationId("saml-", multiTenant, SAML_PROVIDER_ID);

            MvcResult mvcResult = mockMvc.perform(
                get("/saml2/authenticate/" + registrationId).session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();

            MultiValueMap<String, String> queryParams = getQueryParams(mvcResult);

            String samlResponse = testIdentityProviderServer.createSamlResponse(
                decode(queryParams.getFirst("SAMLRequest")), nameId, EMAIL);

            return mockMvc.perform(
                post("/login/saml2/sso/" + registrationId).session(session)
                    .param("RelayState", decode(queryParams.getFirst("RelayState")))
                    .param("SAMLResponse", samlResponse));
        }

        private static String decode(String value) {
            return UriUtils.decode(value, "UTF-8");
        }

        private void stubUser(boolean multiTenant, User user) {
            when(tenantService.isMultiTenantEnabled()).thenReturn(multiTenant);
            when(tenantService.getTenantIds()).thenReturn(List.of(TENANT_ID));
            when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
            when(userService.fetchUserByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(userService.fetchUserByLogin(LOGIN)).thenReturn(Optional.of(user));
            when(
                userService.findOrCreateSocialUser(
                    anyString(), any(), any(), any(), anyString(), anyString(), eq(false), anyString(),
                    anyLong()))
                        .thenReturn(user);
        }

        @TestConfiguration
        @ComponentScan(
            basePackages = {
                "com.bytechef.ee.platform.user.facade", "com.bytechef.ee.security.sso", "com.bytechef.security.config",
                "com.bytechef.security.web.oauth2"
            },
            excludeFilters = @Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class))
        static class SsoSignInTestConfiguration {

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
    @TestPropertySource(properties = "bytechef.security.social-login.enabled=false")
    class WithoutSocialLogin extends SsoSignIn {
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.security.social-login.enabled=true",
        "bytechef.security.social-login.google.client-id=google-client",
        "bytechef.security.social-login.google.client-secret=google-secret"
    })
    class WithSocialLogin extends SsoSignIn {

        @Test
        void testGoogleSignInStillStarts() throws Exception {
            mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(redirectedUrlPattern("https://accounts.google.com/**"));
        }
    }
}

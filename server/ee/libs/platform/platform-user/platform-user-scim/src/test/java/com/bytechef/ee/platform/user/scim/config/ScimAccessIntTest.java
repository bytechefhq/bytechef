/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.scim.web.authentication.ScimClientAuthentication;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.service.ScimGroupService;
import com.bytechef.ee.platform.user.service.ScimUserService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.config.SecurityConfiguration;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimAccessIntTest {

    private static final long IDENTITY_PROVIDER_ID = 5L;
    private static final MediaType SCIM_JSON = MediaType.parseMediaType("application/scim+json");
    private static final String TENANT_ID = "000001";

    @AutoConfigureMockMvc
    @EnableConfigurationProperties(ApplicationProperties.class)
    @ImportAutoConfiguration({
        HttpMessageConvertersAutoConfiguration.class, JacksonAutoConfiguration.class, WebMvcAutoConfiguration.class
    })
    @SpringBootTest(
        classes = {
            SecurityConfiguration.class, ApplicationProperties.class, RememberMeKey.class,
            ScimAccess.ScimAccessTestConfiguration.class
        },
        properties = {
            "bytechef.edition=ee",
            "bytechef.security.content-security-policy=default-src 'self'",
            "bytechef.security.remember-me.key=scim-access-int-test"
        })
    abstract static class ScimAccess {

        @MockitoBean
        private AuthenticationFailureHandler authenticationFailureHandler;

        @MockitoBean
        private AuthenticationSuccessHandler authenticationSuccessHandler;

        @MockitoBean
        protected AuthorityService authorityService;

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
        protected ScimGroupService scimGroupService;

        @MockitoBean
        protected ScimUserService scimUserService;

        @MockitoBean
        private TenantService tenantService;

        @MockitoBean
        protected UserService userService;

        @BeforeEach
        void beforeEach() {
            IdentityProvider identityProvider = new IdentityProvider();

            identityProvider.setId(IDENTITY_PROVIDER_ID);
            identityProvider.setName("Okta");

            when(userService.isUserActivated(any())).thenReturn(true);
            when(tenantService.getTenantIds()).thenReturn(List.of(getTenantId()));
            when(identityProviderService.fetchByScimKey(any())).thenReturn(Optional.empty());
            when(identityProviderService.fetchByScimKey(createScimKey(getTenantId())))
                .thenAnswer(invocation -> getTenantId().equals(TenantContext.getCurrentTenantId())
                    ? Optional.of(identityProvider) : Optional.empty());
        }

        abstract String getTenantId();

        protected void assertNoUserIsReadOrChanged() {
            verify(userService, atLeast(0)).isUserActivated(any());
            verifyNoMoreInteractions(userService);
            verifyNoInteractions(authorityService, scimGroupService, scimUserService);
        }

        @ParameterizedTest
        @MethodSource("com.bytechef.ee.platform.user.scim.config.ScimAccessIntTest#scimRequests")
        void testScimRequestWithoutAScimApiKeyIsRefused(HttpMethod method, String path) throws Exception {
            assertRefused(createRequest(method, path));
        }

        @ParameterizedTest
        @MethodSource("com.bytechef.ee.platform.user.scim.config.ScimAccessIntTest#scimSessionRequests")
        void testScimRequestOfASignedInUserIsRefused(HttpMethod method, String path, String authority)
            throws Exception {

            assertRefused(
                createRequest(method, path)
                    .with(user("someone").authorities(new SimpleGrantedAuthority(authority))));
        }

        @ParameterizedTest
        @MethodSource("com.bytechef.ee.platform.user.scim.config.ScimAccessIntTest#scimSessionRequests")
        void testScimRequestOfASignedInUserWithAnInvalidScimApiKeyIsRefused(
            HttpMethod method, String path, String authority) throws Exception {

            assertRefused(
                createRequest(method, path)
                    .header("Authorization", "Bearer unknown-key")
                    .with(user("someone").authorities(new SimpleGrantedAuthority(authority))));
        }

        @ParameterizedTest
        @MethodSource("com.bytechef.ee.platform.user.scim.config.ScimAccessIntTest#scimRequests")
        void testScimRequestWithAWrongScimApiKeyOfTheTenantIsRefused(HttpMethod method, String path)
            throws Exception {

            assertRefused(
                createRequest(method, path)
                    .header("Authorization", "Bearer scim_" + getTenantId() + "_" + "x".repeat(43)));
        }

        protected static String createScimKey(String tenantId) {
            return "scim_" + tenantId + "_" + "a_-".repeat(14) + "b";
        }

        private void assertRefused(MockHttpServletRequestBuilder requestBuilder) throws Exception {
            MvcResult mvcResult = mockMvc.perform(requestBuilder)
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getStatus()).isIn(401, 403, 404);

            assertNoUserIsReadOrChanged();
        }

        protected static MockHttpServletRequestBuilder createRequest(HttpMethod method, String path) {
            return request(method, URI.create(path)).with(csrf())
                .contentType(SCIM_JSON)
                .content("{\"schemas\":[],\"userName\":\"other\",\"displayName\":\"Other\",\"Operations\":[]}");
        }

        @TestConfiguration
        @ComponentScan(
            basePackages = "com.bytechef.ee.platform.user.scim",
            excludeFilters = {
                @Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class),
                @Filter(type = FilterType.REGEX, pattern = ".*Test(\\$.*|Configuration)")
            })
        static class ScimAccessTestConfiguration {

            @Bean
            List<SpaWebFilterContributor> spaWebFilterContributors() {
                return List.of();
            }
        }
    }

    abstract static class ScimAccessWithoutSso extends ScimAccess {

        @ParameterizedTest
        @MethodSource("com.bytechef.ee.platform.user.scim.config.ScimAccessIntTest#scimRequests")
        void testThereIsNoScimAddress(HttpMethod method, String path) throws Exception {
            MvcResult mvcResult = mockMvc.perform(
                createRequest(method, path)
                    .header("Authorization", "Bearer " + createScimKey(getTenantId())))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getStatus()).isIn(401, 403, 404);

            assertNoUserIsReadOrChanged();
        }
    }

    abstract static class ScimAccessWithSso extends ScimAccess {

        @Test
        void testListUsersWithTheScimApiKey() throws Exception {
            when(scimUserService.getUsers(eq(IDENTITY_PROVIDER_ID), any()))
                .thenReturn(new PageImpl<>(List.of(createUser())));

            mockMvc.perform(
                get("/api/scim/v2/Users").header("Authorization", "Bearer " + createScimKey(getTenantId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.Resources[0].userName").value("someone"));
        }

        @Test
        void testAnAdministratorWithTheScimApiKeyActsAsTheScimClient() throws Exception {
            AtomicReference<Authentication> authentication = new AtomicReference<>();

            when(scimUserService.getUsers(eq(IDENTITY_PROVIDER_ID), any())).thenAnswer(invocation -> {
                SecurityContext securityContext = SecurityContextHolder.getContext();

                authentication.set(securityContext.getAuthentication());

                return new PageImpl<>(List.of(createUser()));
            });

            mockMvc.perform(
                get("/api/scim/v2/Users").header("Authorization", "Bearer " + createScimKey(getTenantId()))
                    .with(user("admin").authorities(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))))
                .andExpect(status().isOk());

            assertThat(authentication.get()).isInstanceOf(ScimClientAuthentication.class)
                .returns("scim:Okta (5)", Authentication::getName);
            assertThat(authentication.get()
                .getAuthorities()).isEmpty();
        }

        @Test
        void testDeleteUserWithTheScimApiKeyNeedsNoCsrfToken() throws Exception {
            when(scimUserService.fetchUser(IDENTITY_PROVIDER_ID, 1L)).thenReturn(Optional.of(createUser()));
            when(userService.deactivate(1L)).thenReturn(Optional.of(createUser()));

            mockMvc.perform(
                request(HttpMethod.DELETE, "/api/scim/v2/Users/1")
                    .header("Authorization", "Bearer " + createScimKey(getTenantId())))
                .andExpect(status().isNoContent());

            verify(userService).deactivate(1L);
            verify(userService, never()).delete(any());
        }

        private static User createUser() {
            User user = new User();

            user.setActivated(true);
            user.setId(1L);
            user.setLogin("someone.login");
            user.setScimUserName("someone");

            return user;
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.security.sso.enabled=false", "bytechef.tenant.mode=single"
    })
    class SingleTenantWithoutSso extends ScimAccessWithoutSso {

        @Override
        String getTenantId() {
            return TenantContext.DEFAULT_TENANT_ID;
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.security.sso.enabled=true", "bytechef.tenant.mode=single"
    })
    class SingleTenantWithSso extends ScimAccessWithSso {

        @Override
        String getTenantId() {
            return TenantContext.DEFAULT_TENANT_ID;
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.security.sso.enabled=false", "bytechef.tenant.mode=multi"
    })
    class MultiTenantWithoutSso extends ScimAccessWithoutSso {

        @Override
        String getTenantId() {
            return TENANT_ID;
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.security.sso.enabled=true", "bytechef.tenant.mode=multi"
    })
    class MultiTenantWithSso extends ScimAccessWithSso {

        @Override
        String getTenantId() {
            return TENANT_ID;
        }
    }

    static Stream<Arguments> scimRequests() {
        List<HttpMethod> methods = List.of(
            HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);
        List<String> paths = List.of(
            "/api/scim/v2/Groups", "/api/scim/v2/Groups/1", "/api/scim/v2/ResourceTypes", "/api/scim/v2/Schemas",
            "/api/scim/v2/ServiceProviderConfig", "/api/scim/v2/Users", "/api/scim/v2/Users/1",
            "/api/%73cim/v2/Groups", "/api/%73cim/v2/Users", "/api/%73cim/v2/Users/1");

        return methods.stream()
            .flatMap(method -> paths.stream()
                .map(path -> Arguments.of(method, path)));
    }

    static Stream<Arguments> scimSessionRequests() {
        return scimRequests()
            .flatMap(arguments -> Stream.of(AuthorityConstants.ADMIN, AuthorityConstants.USER)
                .map(authority -> Arguments.of(arguments.get()[0], arguments.get()[1], authority)));
    }
}

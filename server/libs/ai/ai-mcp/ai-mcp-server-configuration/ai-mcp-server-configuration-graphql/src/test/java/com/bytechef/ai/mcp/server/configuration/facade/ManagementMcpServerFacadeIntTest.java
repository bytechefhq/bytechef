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

package com.bytechef.ai.mcp.server.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.data.jdbc.converter.EncryptedMapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.EncryptedStringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.encryption.Encryption;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.configuration.service.PropertyServiceImpl;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.expression.SecurityExpressionRoot;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionOperations;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockReset;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ManagementMcpServerFacadeIntTest.ManagementMcpServerFacadeIntTestConfiguration.class,
    properties = "bytechef.public-url=http://localhost:8080", webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ManagementMcpServerFacadeIntTest {

    private static final String MCP_SERVER_PROPERTY_KEY = "mcp.server";
    private static final int THREAD_COUNT = 8;

    @Autowired
    private ManagementMcpServerFacade managementMcpServerFacade;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private PropertyService propertyService;

    @BeforeEach
    void beforeEach() {
        propertyRepository.deleteAll();
    }

    @AfterEach
    void afterEach() {
        propertyRepository.deleteAll();
    }

    @Test
    void testGetManagementMcpServerUrlFirstTimeSavesOnlyTheSecretKey() {
        assertThat(fetchMcpServerProperty()).isEmpty();

        String url = managementMcpServerFacade.getManagementMcpServerUrl();

        Map<String, ?> value = getMcpServerPropertyValue();

        assertThat(value).containsOnlyKeys("secretKey");
        assertThat(url).isEqualTo("http://localhost:8080/api/management/" + value.get("secretKey") + "/mcp");
        assertThat(managementMcpServerFacade.getManagementMcpServerUrl()).isEqualTo(url);
    }

    @Test
    void testConcurrentFirstCallsReturnTheSameUrl() throws Exception {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(THREAD_COUNT);
        List<Future<String>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(THREAD_COUNT)) {
            for (int i = 0; i < THREAD_COUNT; i++) {
                futures.add(executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    return managementMcpServerFacade.getManagementMcpServerUrl();
                }));
            }
        }

        String url = managementMcpServerFacade.getManagementMcpServerUrl();

        for (Future<String> future : futures) {
            assertThat(future.get()).isEqualTo(url);
        }

        assertThat(propertyRepository.count()).isEqualTo(1);
    }

    @Test
    void testGetManagementMcpServerUrlReusesTheStoredSecretKey() {
        saveSecretKey("abc");

        assertThat(managementMcpServerFacade.getManagementMcpServerUrl())
            .isEqualTo("http://localhost:8080/api/management/abc/mcp");

        assertThat(getMcpServerPropertyValue()).isEqualTo(Map.of("secretKey", "abc"));
        assertThat(propertyRepository.count()).isEqualTo(1);
    }

    @Test
    void testGetManagementMcpServerCanonicalUrlReturnsTenantlessUrlWithoutTouchingTheProperty() {
        assertThat(managementMcpServerFacade.getManagementMcpServerCanonicalUrl())
            .isEqualTo("http://localhost:8080/api/management/mcp");

        assertThat(fetchMcpServerProperty()).isEmpty();
    }

    @Test
    void testUpdateManagementMcpServerUrlRotatesTheSecretKeyAndDropsTheLegacyAuthenticationFlag() {
        propertyService.save(
            MCP_SERVER_PROPERTY_KEY, Map.of("authentication", true, "secretKey", "abc"), Property.Scope.PLATFORM,
            null);

        String url = managementMcpServerFacade.updateManagementMcpServerUrl();

        Map<String, ?> value = getMcpServerPropertyValue();

        assertThat(value).containsOnlyKeys("secretKey");
        assertThat(value.get("secretKey")).isNotEqualTo("abc");
        assertThat(url).isEqualTo("http://localhost:8080/api/management/" + value.get("secretKey") + "/mcp");
    }

    @Nested
    @TestPropertySource(properties = "bytechef.public-url=http://localhost:8080/")
    class TrailingSlashPublicUrlIntTest {

        @Autowired
        private ManagementMcpServerFacade trailingSlashManagementMcpServerFacade;

        @Test
        void testGetManagementMcpServerCanonicalUrlStripsTrailingSlashFromPublicUrl() {
            assertThat(trailingSlashManagementMcpServerFacade.getManagementMcpServerCanonicalUrl())
                .isEqualTo("http://localhost:8080/api/management/mcp");
        }

        @Test
        void testGetManagementMcpServerUrlStripsTrailingSlashFromPublicUrl() {
            saveSecretKey("abc");

            assertThat(trailingSlashManagementMcpServerFacade.getManagementMcpServerUrl())
                .isEqualTo("http://localhost:8080/api/management/abc/mcp");
        }
    }

    @Nested
    @Import(ManagementMcpServerFacadeIntTest.MethodSecurityConfiguration.class)
    class MethodSecurityIntTest {

        @Autowired
        private ManagementMcpServerFacade securedManagementMcpServerFacade;

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testMemberGetsTheCanonicalUrl() {
            authenticate("ROLE_USER");

            assertThat(securedManagementMcpServerFacade.getManagementMcpServerCanonicalUrl())
                .isEqualTo("http://localhost:8080/api/management/mcp");
        }

        @Test
        void testMemberMayNotReadOrRotateTheSecretKeyUrl() {
            authenticate("ROLE_USER");

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedManagementMcpServerFacade.getManagementMcpServerUrl());
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedManagementMcpServerFacade.updateManagementMcpServerUrl());

            assertThat(fetchMcpServerProperty()).isEmpty();
        }

        @Test
        void testAdminReadsTheSecretKeyUrl() {
            authenticate("ROLE_ADMIN");

            saveSecretKey("abc");

            assertThat(securedManagementMcpServerFacade.getManagementMcpServerUrl())
                .isEqualTo("http://localhost:8080/api/management/abc/mcp");
        }

        @Test
        void testUnauthenticatedCallerGetsNoUrl() {
            assertThatExceptionOfType(AuthenticationCredentialsNotFoundException.class)
                .isThrownBy(() -> securedManagementMcpServerFacade.getManagementMcpServerCanonicalUrl());
        }

        private void authenticate(String authority) {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        "user", "n/a", List.of(new SimpleGrantedAuthority(authority))));
        }
    }

    private Optional<Property> fetchMcpServerProperty() {
        return propertyService.fetchProperty(MCP_SERVER_PROPERTY_KEY, Property.Scope.PLATFORM, null);
    }

    private Map<String, ?> getMcpServerPropertyValue() {
        Property property = fetchMcpServerProperty().orElseThrow();

        return property.getValue();
    }

    private void saveSecretKey(String secretKey) {
        propertyService.save(MCP_SERVER_PROPERTY_KEY, Map.of("secretKey", secretKey), Property.Scope.PLATFORM, null);
    }

    @Configuration
    @EnableMethodSecurity
    static class MethodSecurityConfiguration {

        @Bean
        static MethodSecurityExpressionHandler methodSecurityExpressionHandler() {
            return new TenantAdminMethodSecurityExpressionHandler();
        }
    }

    static class TenantAdminMethodSecurityExpressionHandler extends DefaultMethodSecurityExpressionHandler {

        @Override
        public EvaluationContext createEvaluationContext(
            Supplier<? extends Authentication> authentication, MethodInvocation methodInvocation) {

            StandardEvaluationContext context =
                (StandardEvaluationContext) super.createEvaluationContext(authentication, methodInvocation);
            TenantAdminSecurityExpressionRoot root =
                new TenantAdminSecurityExpressionRoot(authentication, methodInvocation);

            root.setAuthorizationManagerFactory(getAuthorizationManagerFactory());
            root.setDefaultRolePrefix(getDefaultRolePrefix());
            root.setPermissionEvaluator(getPermissionEvaluator());

            context.setRootObject(root);

            return context;
        }
    }

    static class TenantAdminSecurityExpressionRoot extends SecurityExpressionRoot<MethodInvocation>
        implements MethodSecurityExpressionOperations {

        private Object filterObject;
        private Object returnObject;

        TenantAdminSecurityExpressionRoot(
            Supplier<? extends Authentication> authentication, MethodInvocation methodInvocation) {

            super(authentication, methodInvocation);
        }

        public boolean isTenantAdmin() {
            return hasAuthority("ROLE_ADMIN");
        }

        @Override
        public void setFilterObject(Object filterObject) {
            this.filterObject = filterObject;
        }

        @Override
        public Object getFilterObject() {
            return filterObject;
        }

        @Override
        public void setReturnObject(Object returnObject) {
            this.returnObject = returnObject;
        }

        @Override
        public Object getReturnObject() {
            return returnObject;
        }

        @Override
        public Object getThis() {
            return this;
        }
    }

    @ComponentScan(basePackages = "com.bytechef.encryption")
    @Configuration
    @EnableAutoConfiguration(excludeName = "org.springframework.boot.graphql.autoconfigure.GraphQlAutoConfiguration")
    @EnableConfigurationProperties(ApplicationProperties.class)
    @Import({
        JacksonConfiguration.class, LiquibaseConfiguration.class, ManagementMcpServerFacadeImpl.class,
        PostgreSQLContainerConfiguration.class, PropertyServiceImpl.class
    })
    static class ManagementMcpServerFacadeIntTestConfiguration {

        @Bean
        EncryptionKey encryptionKey() {
            return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
        }

        @Configuration
        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class ManagementMcpServerFacadeIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final Encryption encryption;
            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI2")
            ManagementMcpServerFacadeIntTestJdbcConfiguration(Encryption encryption, ObjectMapper objectMapper) {
                this.encryption = encryption;
                this.objectMapper = objectMapper;
            }

            @Override
            protected List<?> userConverters() {
                return Arrays.asList(
                    new EncryptedMapWrapperToStringConverter(encryption, objectMapper),
                    new EncryptedStringToMapWrapperConverter(encryption, objectMapper));
            }
        }
    }

    @Nested
    @ContextConfiguration(classes = MethodSecurityEnforcement.MethodSecurityConfiguration.class)
    class MethodSecurityEnforcement {

        @Autowired
        private PermissionService permissionService;

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @ParameterizedTest
        @MethodSource("managementMcpServerOperations")
        void testManagementMcpServerDeniesACallerWhoIsNotTheTenantAdmin(GuardedOperation guardedOperation) {
            authenticate(AuthorityConstants.USER);

            when(permissionService.isTenantAdmin()).thenReturn(false);

            assertThatThrownBy(() -> guardedOperation.invoke(managementMcpServerFacade))
                .isInstanceOf(AccessDeniedException.class);

            assertThat(propertyRepository.findAll()).isEmpty();
        }

        @ParameterizedTest
        @MethodSource("managementMcpServerOperations")
        void testManagementMcpServerAllowsTheTenantAdmin(GuardedOperation guardedOperation) {
            authenticate(AuthorityConstants.ADMIN);

            when(permissionService.isTenantAdmin()).thenReturn(true);

            assertThatCode(() -> guardedOperation.invoke(managementMcpServerFacade))
                .doesNotThrowAnyException();
        }

        static Stream<Named<GuardedOperation>> managementMcpServerOperations() {
            return Stream.of(
                Named.of(
                    "getManagementMcpServerUrl",
                    (GuardedOperation) ManagementMcpServerFacade::getManagementMcpServerUrl),
                Named.of(
                    "updateManagementMcpServerUrl",
                    (GuardedOperation) ManagementMcpServerFacade::updateManagementMcpServerUrl));
        }

        private static void authenticate(String authority) {
            SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

            securityContext.setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "alice", "credentials", List.of(new SimpleGrantedAuthority(authority))));

            SecurityContextHolder.setContext(securityContext);
        }

        @FunctionalInterface
        interface GuardedOperation {

            void invoke(ManagementMcpServerFacade managementMcpServerFacade);
        }

        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        static class MethodSecurityConfiguration {

            @Bean
            PermissionService permissionService() {
                return mock(PermissionService.class, MockReset.withSettings(MockReset.AFTER));
            }
        }
    }
}

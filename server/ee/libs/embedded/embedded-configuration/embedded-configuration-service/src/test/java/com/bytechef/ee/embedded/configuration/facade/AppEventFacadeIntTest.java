/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.embedded.configuration.config.IntegrationIntTestConfiguration;
import com.bytechef.ee.embedded.configuration.config.IntegrationIntTestConfigurationSharedMocks;
import com.bytechef.ee.embedded.configuration.domain.AppEvent;
import com.bytechef.ee.embedded.configuration.exception.AppEventErrorType;
import com.bytechef.ee.embedded.configuration.repository.AppEventRepository;
import com.bytechef.ee.embedded.configuration.service.AppEventService;
import com.bytechef.ee.embedded.configuration.service.AppEventServiceImpl;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationToken;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.util.PostgreSQLLockUtils;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.User;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        IntegrationIntTestConfiguration.class, AppEventFacadeIntTest.MethodSecurityConfiguration.class
    },
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
@IntegrationIntTestConfigurationSharedMocks
class AppEventFacadeIntTest {

    private static final String SCHEMA = "{\"type\":\"object\"}";

    @Autowired
    private AppEventFacade appEventFacade;

    @Autowired
    private AppEventRepository appEventRepository;

    @Autowired
    private AppEventService appEventService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        appEventRepository.deleteAll();
    }

    @Test
    void testTenantAdminReachesEveryOperation() {
        authenticate(tenantAdmin());

        AppEvent appEvent = appEventFacade.create(newAppEvent("orderCreated", "{\"type\":\"object\"}"));

        long appEventId = appEvent.getId();

        assertThat(appEventRepository.findById(appEventId))
            .get()
            .extracting(AppEvent::getName)
            .isEqualTo("orderCreated");

        appEvent.setName("orderUpdated");
        appEvent.setSchema("{\"type\":\"string\"}");

        AppEvent updatedAppEvent = appEventFacade.update(appEvent);

        assertThat(updatedAppEvent.getName()).isEqualTo("orderUpdated");

        AppEvent storedAppEvent = appEventRepository.findById(appEventId)
            .orElseThrow();

        assertThat(storedAppEvent.getName()).isEqualTo("orderUpdated");
        assertThat(storedAppEvent.getSchema()).isEqualTo("{\"type\":\"string\"}");

        assertThat(appEventFacade.getAppEvent(appEventId))
            .extracting(AppEvent::getName)
            .isEqualTo("orderUpdated");
        assertThat(appEventFacade.getAppEvents())
            .extracting(AppEvent::getId)
            .containsExactly(appEventId);

        assertThat(appEventFacade.delete(appEventId)).isTrue();

        assertThat(appEventRepository.findById(appEventId)).isEmpty();
        assertThat(appEventFacade.delete(appEventId)).isFalse();
    }

    @Test
    void testNonAdminIsDeniedBeforeTheServiceIsCalled() {
        AppEvent existingAppEvent = appEventRepository.save(newAppEvent("orderCreated", "{\"type\":\"object\"}"));

        long existingAppEventId = existingAppEvent.getId();

        for (Authentication authentication : List.of(nonAdmin(), connectedUser())) {
            authenticate(authentication);

            AppEvent newAppEvent = newAppEvent("orderShipped", "{\"type\":\"object\"}");

            AppEvent changedAppEvent = appEventRepository.findById(existingAppEventId)
                .orElseThrow();

            changedAppEvent.setName("orderUpdated");

            assertThatThrownBy(() -> appEventFacade.create(newAppEvent))
                .as("create denied to %s", authentication.getName())
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appEventFacade.update(changedAppEvent))
                .as("update denied to %s", authentication.getName())
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appEventFacade.delete(existingAppEventId))
                .as("delete denied to %s", authentication.getName())
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appEventFacade.getAppEvent(existingAppEventId))
                .as("getAppEvent denied to %s", authentication.getName())
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appEventFacade.getAppEvents())
                .as("getAppEvents denied to %s", authentication.getName())
                .isInstanceOf(AccessDeniedException.class);
        }

        List<AppEvent> appEvents = appEventRepository.findAll();

        assertThat(appEvents)
            .extracting(AppEvent::getId)
            .containsExactly(existingAppEventId);
        assertThat(appEvents)
            .extracting(AppEvent::getName)
            .containsExactly("orderCreated");
    }

    @Test
    void testANameCanBeUsedOnlyOnce() {
        authenticate(tenantAdmin());

        appEventFacade.create(newAppEvent("order.placed", SCHEMA));

        AppEvent otherAppEvent = appEventFacade.create(newAppEvent("order.shipped", SCHEMA));
        AppEvent duplicateAppEvent = newAppEvent("order.placed", SCHEMA);

        assertThatErrorType(
            () -> appEventFacade.create(duplicateAppEvent), AppEventErrorType.NAME_ALREADY_USED);

        otherAppEvent.setName("order.placed");

        assertThatErrorType(
            () -> appEventFacade.update(otherAppEvent), AppEventErrorType.NAME_ALREADY_USED);

        assertThat(appEventRepository.findAll())
            .extracting(AppEvent::getName)
            .containsExactlyInAnyOrder("order.placed", "order.shipped");
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void testANameThatIsNotAddressableIsRefused(String name) {
        authenticate(tenantAdmin());

        AppEvent appEvent = appEventFacade.create(newAppEvent("order.placed", SCHEMA));
        AppEvent invalidAppEvent = newAppEvent(name, SCHEMA);

        assertThatErrorType(() -> appEventFacade.create(invalidAppEvent), AppEventErrorType.INVALID_NAME);

        appEvent.setName(name);

        assertThatErrorType(() -> appEventFacade.update(appEvent), AppEventErrorType.INVALID_NAME);

        assertThat(appEventRepository.findAll())
            .extracting(AppEvent::getName)
            .containsExactly("order.placed");
    }

    @ParameterizedTest
    @MethodSource("validNames")
    void testAnAddressableNameIsAccepted(String name) {
        authenticate(tenantAdmin());

        AppEvent appEvent = appEventFacade.create(newAppEvent(name, SCHEMA));

        assertThat(appEvent.getName()).isEqualTo(name);
    }

    @Test
    void testTheSchemaOfAnEventWithAnOlderNameCanBeChanged() {
        AppEvent appEvent = appEventRepository.save(newAppEvent("Order placed", SCHEMA));

        authenticate(tenantAdmin());

        appEvent.setSchema("{\"type\":\"string\"}");

        AppEvent updatedAppEvent = appEventFacade.update(appEvent);

        assertThat(updatedAppEvent.getName()).isEqualTo("Order placed");
        assertThat(updatedAppEvent.getSchema()).isEqualTo("{\"type\":\"string\"}");
    }

    @Test
    void testFetchAppEventIsCaseSensitive() {
        AppEvent appEvent = appEventRepository.save(newAppEvent("order.placed", SCHEMA));

        assertThat(appEventService.fetchAppEvent("order.placed")).contains(appEvent);
        assertThat(appEventService.fetchAppEvent("Order.placed")).isEmpty();
    }

    @Test
    void testTwoRequestsForTheSameNameGiveOneEventAndOneRefusal() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(AppEventServiceImpl.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();
        logger.addAppender(listAppender);

        CountDownLatch firstAppEventInserted = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            Future<?> firstRequest = executorService.submit(() -> {
                authenticate(tenantAdmin());

                transactionTemplate.executeWithoutResult(transactionStatus -> {
                    appEventFacade.create(newAppEvent("order.placed", SCHEMA));

                    firstAppEventInserted.countDown();

                    PostgreSQLLockUtils.awaitBlockedTransaction(jdbcTemplate, "app_event");
                });
            });

            assertThat(firstAppEventInserted.await(30, TimeUnit.SECONDS)).isTrue();

            Future<?> secondRequest = executorService.submit(() -> {
                authenticate(tenantAdmin());

                appEventFacade.create(newAppEvent("order.placed", SCHEMA));
            });

            firstRequest.get(60, TimeUnit.SECONDS);

            assertThatThrownBy(() -> secondRequest.get(60, TimeUnit.SECONDS))
                .cause()
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    configurationException -> {
                        assertThat(configurationException.getErrorKey())
                            .isEqualTo(AppEventErrorType.NAME_ALREADY_USED.getErrorKey());
                        assertThat(configurationException)
                            .hasMessage("App event name 'order.placed' is already used")
                            .hasNoCause();
                    });
        } finally {
            executorService.shutdownNow();
            logger.detachAppender(listAppender);
        }

        assertThat(listAppender.list)
            .singleElement()
            .extracting(loggingEvent -> ((ThrowableProxy) loggingEvent.getThrowableProxy()).getThrowable())
            .isInstanceOf(DuplicateKeyException.class);

        assertThat(appEventRepository.findAll())
            .extracting(AppEvent::getName)
            .containsExactly("order.placed");
    }

    private static void assertThatErrorType(ThrowingCallable throwingCallable, AppEventErrorType appEventErrorType) {
        assertThatThrownBy(throwingCallable).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> {
                assertThat(configurationException.getErrorKey()).isEqualTo(appEventErrorType.getErrorKey());
                assertThat(configurationException.getEntityClass()).isEqualTo(AppEvent.class);
            });
    }

    private static Stream<String> invalidNames() {
        return Stream.of("a/b", ".hidden", "-order", "order placed", "order?", "", "a".repeat(257));
    }

    private static Stream<String> validNames() {
        return Stream.of("a", "Order_placed-2.v1", "1st", "a".repeat(256));
    }

    private static void authenticate(Authentication authentication) {
        SecurityContextHolder.setContext(new SecurityContextImpl(authentication));
    }

    private static Authentication connectedUser() {
        return new EmbeddedApiKeyAuthenticationToken(
            Environment.PRODUCTION.ordinal(), 1L, new User("external-user-1", "", List.of()), false);
    }

    private static AppEvent newAppEvent(String name, String schema) {
        AppEvent appEvent = new AppEvent();

        appEvent.setName(name);
        appEvent.setSchema(schema);

        return appEvent;
    }

    private static Authentication nonAdmin() {
        return new UsernamePasswordAuthenticationToken(
            "user", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.USER)));
    }

    private static Authentication tenantAdmin() {
        return new UsernamePasswordAuthenticationToken(
            "admin", "n/a",
            List.of(
                new SimpleGrantedAuthority(AuthorityConstants.ADMIN),
                new SimpleGrantedAuthority(AuthorityConstants.USER)));
    }

    @Configuration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    static class MethodSecurityConfiguration {

        @Bean("permissionService")
        PermissionService permissionService() {
            PermissionService permissionService = mock(PermissionService.class);

            when(permissionService.isTenantAdmin())
                .thenAnswer(invocation -> SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN));

            return permissionService;
        }
    }
}

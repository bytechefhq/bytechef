/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.type;

import com.bytechef.ee.platform.variable.config.VariableIntTestConfiguration;
import com.bytechef.ee.platform.variable.domain.Variable;
import com.bytechef.ee.platform.variable.domain.VariableScope;
import com.bytechef.ee.platform.variable.exception.VariableErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.configuration.service.PropertyService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 */
@SpringBootTest(classes = VariableIntTestConfiguration.class)
@ActiveProfiles("testint")
class VariableServiceIntTest {

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private VariableService variableService;

    @AfterEach
    void afterEach() {
        propertyRepository.deleteAll();
    }

    @Test
    void testCreateListUpdateDeleteRoundTrip() {
        Variable created = variableService.create(VariableScope.workspace(1049L), 0L, "API_URL", "https://a");

        assertThat(variableService.getVariables(VariableScope.workspace(1049L), 0L)).extracting(Variable::name)
            .containsExactly("API_URL");
        assertThat(variableService.getVariables(VariableScope.workspace(1049L), 1L)).isEmpty();
        assertThat(variableService.getVariables(VariableScope.embedded(), 0L)).isEmpty();

        variableService.update(VariableScope.workspace(1049L), 0L, created.id(), "BASE_URL", "https://b");

        assertThat(variableService.getVariableMap(VariableScope.workspace(1049L), 0L))
            .containsExactly(Map.entry("BASE_URL", "https://b"));

        List<Variable> renamedVariables = variableService.getVariables(VariableScope.workspace(1049L), 0L);

        assertThat(renamedVariables).extracting(Variable::id)
            .containsExactly(created.id());

        variableService.delete(VariableScope.workspace(1049L), 0L, created.id());

        assertThat(variableService.getVariables(VariableScope.workspace(1049L), 0L)).isEmpty();
    }

    @Test
    void testEmbeddedScopeStoresNullScopeId() {
        variableService.create(VariableScope.embedded(), 2L, "REGION", "eu");

        assertThat(variableService.getVariableMap(VariableScope.embedded(), 2L)).containsEntry("REGION", "eu");
        assertThat(variableService.getVariableMap(VariableScope.workspace(1049L), 2L)).doesNotContainKey("REGION");
    }

    @Test
    void testDuplicateNameIsRejected() {
        variableService.create(VariableScope.embedded(), 1L, "DUP", "1");

        assertThatThrownBy(() -> variableService.create(VariableScope.embedded(), 1L, "DUP", "2"))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testConcurrentEmbeddedCreateOfSameNameRejectsOneSide() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            Callable<Optional<ConfigurationException>> raceTask = () -> {
                start.await();

                try {
                    variableService.create(VariableScope.embedded(), 1L, "RACE", "value");

                    return Optional.empty();
                } catch (ConfigurationException configurationException) {
                    return Optional.of(configurationException);
                }
            };

            Future<Optional<ConfigurationException>> firstFuture = executorService.submit(raceTask);
            Future<Optional<ConfigurationException>> secondFuture = executorService.submit(raceTask);

            start.countDown();

            Optional<ConfigurationException> firstOutcome = firstFuture.get(10, TimeUnit.SECONDS);
            Optional<ConfigurationException> secondOutcome = secondFuture.get(10, TimeUnit.SECONDS);

            List<ConfigurationException> rejections = Stream.of(firstOutcome, secondOutcome)
                .flatMap(Optional::stream)
                .toList();

            assertThat(rejections)
                .as("exactly one racer must be rejected as a duplicate")
                .hasSize(1);
            assertThat(rejections.getFirst()
                .getErrorKey()).isEqualTo(VariableErrorType.VARIABLE_NAME_ALREADY_EXISTS.getErrorKey());

            assertThat(variableService.getVariables(VariableScope.embedded(), 1L)).extracting(Variable::name)
                .containsExactly("RACE");
        } finally {
            executorService.shutdownNow();
        }
    }

    @Test
    void testRenameOntoExistingNameIsRejected() {
        variableService.create(VariableScope.workspace(1049L), 1L, "FIRST", "1");
        Variable second = variableService.create(VariableScope.workspace(1049L), 1L, "SECOND", "2");

        assertThatThrownBy(
            () -> variableService.update(VariableScope.workspace(1049L), 1L, second.id(), "FIRST", "3"))
                .asInstanceOf(type(ConfigurationException.class))
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(VariableErrorType.VARIABLE_NAME_ALREADY_EXISTS.getErrorKey());

        assertThat(variableService.getVariableMap(VariableScope.workspace(1049L), 1L))
            .containsExactly(Map.entry("FIRST", "1"), Map.entry("SECOND", "2"));
    }

    @Test
    void testRenameKeepsTheIdAndCreationAudit() {
        variableService.create(VariableScope.workspace(1049L), 0L, "OLD_NAME", "1");

        List<Variable> storedVariables = variableService.getVariables(VariableScope.workspace(1049L), 0L);

        Variable stored = storedVariables.getFirst();

        Variable renamed = variableService.update(VariableScope.workspace(1049L), 0L, stored.id(), "NEW_NAME", "2");

        assertThat(renamed.id()).isEqualTo(stored.id());
        assertThat(renamed.name()).isEqualTo("NEW_NAME");
        assertThat(renamed.value()).isEqualTo("2");
        assertThat(renamed.createdDate()).isEqualTo(stored.createdDate());
        assertThat(renamed.createdBy()).isEqualTo(stored.createdBy());
    }

    @Test
    void testWorkspacesAreIsolated() {
        Variable workspaceAVariable = variableService.create(VariableScope.workspace(1049L), 0L, "SHARED", "a");

        variableService.create(VariableScope.workspace(2049L), 0L, "SHARED", "b");

        assertThat(variableService.getVariableMap(VariableScope.workspace(2049L), 0L))
            .containsExactly(Map.entry("SHARED", "b"));

        assertThatThrownBy(() -> variableService.update(
            VariableScope.workspace(2049L), 0L, workspaceAVariable.id(), "SHARED", "hijacked"))
                .asInstanceOf(type(ConfigurationException.class))
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(VariableErrorType.VARIABLE_NOT_FOUND.getErrorKey());
        assertThatThrownBy(
            () -> variableService.delete(VariableScope.workspace(2049L), 0L, workspaceAVariable.id()))
                .asInstanceOf(type(ConfigurationException.class))
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(VariableErrorType.VARIABLE_NOT_FOUND.getErrorKey());

        assertThat(variableService.getVariableMap(VariableScope.workspace(1049L), 0L))
            .containsExactly(Map.entry("SHARED", "a"));
    }

    @Test
    void testPropertiesOutsideTheVariablePrefixAreIgnored() {
        propertyService.save("variables.NOT_A_VARIABLE", Map.of("value", "x"), Property.Scope.WORKSPACE, 1049L, 0L);
        propertyService.save("other.KEY", Map.of("value", "y"), Property.Scope.WORKSPACE, 1049L, 0L);

        variableService.create(VariableScope.workspace(1049L), 0L, "REAL", "z");

        assertThat(variableService.getVariableMap(VariableScope.workspace(1049L), 0L))
            .containsExactly(Map.entry("REAL", "z"));
    }

    @Test
    void testConcurrentRenameOntoTheSameNameRejectsOneSide() throws Exception {
        Variable first = variableService.create(VariableScope.workspace(1049L), 2L, "FIRST", "1");
        Variable second = variableService.create(VariableScope.workspace(1049L), 2L, "SECOND", "2");

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            Future<Optional<ConfigurationException>> firstFuture = executorService.submit(
                () -> renameAfter(start, first.id()));
            Future<Optional<ConfigurationException>> secondFuture = executorService.submit(
                () -> renameAfter(start, second.id()));

            start.countDown();

            List<ConfigurationException> rejections = Stream.of(
                firstFuture.get(10, TimeUnit.SECONDS), secondFuture.get(10, TimeUnit.SECONDS))
                .flatMap(Optional::stream)
                .toList();

            assertThat(rejections)
                .as("exactly one rename onto the same name must be rejected")
                .hasSize(1);
            assertThat(rejections.getFirst()
                .getErrorKey()).isEqualTo(VariableErrorType.VARIABLE_NAME_ALREADY_EXISTS.getErrorKey());

            List<String> names = variableService.getVariables(VariableScope.workspace(1049L), 2L)
                .stream()
                .map(Variable::name)
                .toList();

            assertThat(names).hasSize(2)
                .contains("RACED")
                .containsAnyOf("FIRST", "SECOND");
        } finally {
            executorService.shutdownNow();
        }
    }

    private Optional<ConfigurationException> renameAfter(CountDownLatch start, long id) throws InterruptedException {
        start.await();

        try {
            variableService.update(VariableScope.workspace(1049L), 2L, id, "RACED", "value");

            return Optional.empty();
        } catch (ConfigurationException configurationException) {
            return Optional.of(configurationException);
        }
    }

    @Test
    void testDeleteNeverRemovesAReplacementCreatedUnderTheOldName() {
        Variable original = variableService.create(VariableScope.workspace(1049L), 0L, "OLD_NAME", "original");

        Property staleProperty = propertyService.getProperty(
            "variable.OLD_NAME", Property.Scope.WORKSPACE, 1049L, 0L);

        variableService.update(VariableScope.workspace(1049L), 0L, original.id(), "NEW_NAME", "original");

        Variable replacement = variableService.create(VariableScope.workspace(1049L), 0L, "OLD_NAME", "replacement");

        assertThatThrownBy(() -> propertyService.deleteProperty(staleProperty))
            .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(variableService.getVariableMap(VariableScope.workspace(1049L), 0L))
            .containsEntry("NEW_NAME", "original")
            .containsEntry("OLD_NAME", "replacement");

        variableService.delete(VariableScope.workspace(1049L), 0L, original.id());

        assertThat(variableService.getVariables(VariableScope.workspace(1049L), 0L)).extracting(Variable::id)
            .containsExactly(replacement.id());
    }
}

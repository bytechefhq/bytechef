/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent.Language;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.ee.platform.customcomponent.tool.config.CustomComponentToolIntTestConfiguration;
import com.bytechef.ee.platform.customcomponent.tool.exception.CustomComponentToolErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = CustomComponentToolIntTestConfiguration.class)
class CustomComponentToolsIntTest {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;

    @Autowired
    private CustomComponentFacade customComponentFacade;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private CustomComponentTools customComponentTools;
    private ReadCustomComponentTools readCustomComponentTools;

    @BeforeEach
    void beforeEach() {
        authenticate(AuthorityConstants.ADMIN);

        customComponentTools = new CustomComponentTools(customComponentFacade);
        readCustomComponentTools = new ReadCustomComponentTools(customComponentFacade);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM custom_component");

        SecurityContextHolder.clearContext();
    }

    @Test
    void testCreateCustomComponentReturnsTheCreatedComponent() {
        CustomComponent createdCustomComponent = customComponentTools.createCustomComponent(
            "myComponent", Language.JAVASCRIPT);

        CustomComponent customComponent = getCustomComponent("myComponent");

        assertThat(customComponent.getStatus()).isEqualTo(CustomComponent.Status.DRAFT);
        assertThat(createdCustomComponent.getId()).isEqualTo(customComponent.getId());
        assertThat(createdCustomComponent.getName()).isEqualTo("myComponent");
    }

    @Test
    void testCreateCustomComponentThrowsExecutionExceptionOnFacadeFailure() {
        customComponentTools.createCustomComponent("myComponent", Language.JAVASCRIPT);

        assertThatThrownBy(() -> customComponentTools.createCustomComponent("myComponent", Language.JAVASCRIPT))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to create custom component: A custom component named 'myComponent' already exists")
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(CustomComponentToolErrorType.CREATE.getErrorKey());
    }

    @Test
    void testCreateCustomComponentReportsTheExceptionTypeInsteadOfItsMessage() {
        ExecutionException executionException = withCustomComponentTableRenamed(
            () -> customComponentTools.createCustomComponent("myComponent", Language.JAVASCRIPT));

        assertReportsTheExceptionType(executionException, "Failed to create custom component");
    }

    @Test
    void testUpdateCustomComponentSourceReturnsResultingRowDetails() {
        long id = createCustomComponent("myComponent");

        String source = readCustomComponentTools.getCustomComponentSource(id);

        String result = customComponentTools.updateCustomComponentSource(
            id, source.replace("version: 1,", "version: 2,"));

        CustomComponent customComponent = customComponentFacade.getCustomComponent(id);

        assertThat(customComponent.getComponentVersion()).isEqualTo(2);
        assertThat(customComponent.getStatus()).isEqualTo(CustomComponent.Status.DRAFT);
        assertThat(result)
            .isEqualTo("Updated custom component source; resulting row id " + id + ", version 2, status DRAFT.");
    }

    @Test
    void testUpdateCustomComponentSourceThrowsExecutionExceptionOnFacadeFailure() {
        assertThatThrownBy(() -> customComponentTools.updateCustomComponentSource(UNKNOWN_ID, "content"))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to update custom component source: No value present")
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(CustomComponentToolErrorType.UPDATE_SOURCE.getErrorKey());
    }

    @Test
    void testPublishCustomComponentReturnsConfirmationMessage() {
        long id = createCustomComponent("myComponent");

        String result = customComponentTools.publishCustomComponent(id);

        CustomComponent customComponent = customComponentFacade.getCustomComponent(id);

        assertThat(customComponent.getStatus()).isEqualTo(CustomComponent.Status.PUBLISHED);
        assertThat(result).isEqualTo("Published custom component " + id + " (myComponent, version 1).");
    }

    @Test
    void testPublishCustomComponentThrowsExecutionExceptionOnFacadeFailure() {
        assertThatThrownBy(() -> customComponentTools.publishCustomComponent(UNKNOWN_ID))
            .isInstanceOf(ExecutionException.class)
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(CustomComponentToolErrorType.PUBLISH.getErrorKey());
    }

    @Test
    void testDeleteCustomComponentReturnsConfirmationMessage() {
        long id = createCustomComponent("myComponent");

        String result = customComponentTools.deleteCustomComponent(id);

        assertThat(result).isEqualTo("Deleted custom component " + id + ".");
        assertThat(customComponentFacade.getCustomComponents()).isEmpty();
    }

    @Test
    void testDeleteCustomComponentThrowsExecutionExceptionOnFacadeFailure() {
        assertThatThrownBy(() -> customComponentTools.deleteCustomComponent(UNKNOWN_ID))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to delete custom component: No value present")
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(CustomComponentToolErrorType.DELETE.getErrorKey());
    }

    @Test
    void testDeleteCustomComponentReportsAccessDeniedWithoutItsMessage() {
        long id = createCustomComponent("myComponent");

        authenticate(AuthorityConstants.USER);

        assertThatThrownBy(() -> customComponentTools.deleteCustomComponent(id))
            .isInstanceOf(ExecutionException.class)
            .hasMessage(
                "Failed to delete custom component: not permitted, the current user lacks permission for this " +
                    "operation");

        authenticate(AuthorityConstants.ADMIN);

        assertThat(customComponentFacade.getCustomComponents()).extracting(CustomComponent::getId)
            .containsExactly(id);
    }

    @Test
    void testGetCustomComponentSourceReturnsSourceText() {
        long id = createCustomComponent("myComponent");

        String result = readCustomComponentTools.getCustomComponentSource(id);

        assertThat(result).isEqualTo(customComponentFacade.getCustomComponentSource(id))
            .contains("name: \"myComponent\"");
    }

    @Test
    void testGetCustomComponentSourceThrowsExecutionExceptionOnFacadeFailure() {
        assertThatThrownBy(() -> readCustomComponentTools.getCustomComponentSource(UNKNOWN_ID))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to get custom component source: No value present")
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(CustomComponentToolErrorType.GET_SOURCE.getErrorKey());
    }

    @Test
    void testGetCustomComponentSourceReportsTheExceptionTypeInsteadOfItsMessage() {
        long id = createCustomComponent("myComponent");

        ExecutionException executionException = withCustomComponentTableRenamed(
            () -> readCustomComponentTools.getCustomComponentSource(id));

        assertReportsTheExceptionType(executionException, "Failed to get custom component source");
    }

    @Test
    void testListCustomComponentsReturnsFacadeList() {
        long id = createCustomComponent("myComponent");

        List<CustomComponent> result = readCustomComponentTools.listCustomComponents();

        assertThat(result).extracting(CustomComponent::getId)
            .containsExactly(id);
        assertThat(result).extracting(CustomComponent::getName)
            .containsExactly("myComponent");
    }

    @Test
    void testListCustomComponentsThrowsExecutionExceptionOnFacadeFailure() {
        ExecutionException executionException = withCustomComponentTableRenamed(
            () -> readCustomComponentTools.listCustomComponents());

        assertThat(executionException.getErrorKey()).isEqualTo(CustomComponentToolErrorType.LIST.getErrorKey());
        assertReportsTheExceptionType(executionException, "Failed to list custom components");
    }

    private static void assertReportsTheExceptionType(ExecutionException executionException, String failureMessage) {
        Throwable cause = executionException.getCause();

        Class<? extends Throwable> causeClass = cause.getClass();

        assertThat(executionException).hasMessage(failureMessage + ": " + causeClass.getSimpleName());
        assertThat(executionException.getMessage()).doesNotContain("custom_component");
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "admin@localhost.com", null, List.of(new SimpleGrantedAuthority(authority))));

        SecurityContextHolder.setContext(securityContext);
    }

    private long createCustomComponent(String name) {
        customComponentTools.createCustomComponent(name, Language.JAVASCRIPT);

        CustomComponent customComponent = getCustomComponent(name);

        return customComponent.getId();
    }

    private CustomComponent getCustomComponent(String name) {
        List<CustomComponent> customComponents = customComponentFacade.getCustomComponents();

        return customComponents.stream()
            .filter(customComponent -> name.equals(customComponent.getName()))
            .findFirst()
            .orElseThrow();
    }

    private ExecutionException withCustomComponentTableRenamed(Runnable runnable) {
        jdbcTemplate.execute("ALTER TABLE custom_component RENAME TO custom_component_unavailable");

        try {
            return catchThrowableOfType(ExecutionException.class, runnable::run);
        } finally {
            jdbcTemplate.execute("ALTER TABLE custom_component_unavailable RENAME TO custom_component");
        }
    }
}

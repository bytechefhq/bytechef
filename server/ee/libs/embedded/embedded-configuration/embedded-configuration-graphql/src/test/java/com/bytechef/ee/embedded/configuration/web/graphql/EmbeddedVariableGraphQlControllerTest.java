/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.variable.domain.Variable;
import com.bytechef.ee.platform.variable.facade.EmbeddedVariableFacade;
import com.bytechef.ee.platform.variable.web.graphql.VariableInput;
import com.bytechef.ee.platform.variable.web.graphql.VariableResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 */
class EmbeddedVariableGraphQlControllerTest {

    private EmbeddedVariableFacade embeddedVariableFacade;
    private EmbeddedVariableGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        embeddedVariableFacade = mock(EmbeddedVariableFacade.class);
        controller = new EmbeddedVariableGraphQlController(embeddedVariableFacade);
    }

    @Test
    void testEmbeddedVariablesDelegatesWithEmbeddedScope() {
        Variable variable = new Variable(1L, "A", "1", 0, null, null, null, null);

        when(embeddedVariableFacade.getEmbeddedVariables(0L)).thenReturn(List.of(variable));

        assertThat(controller.embeddedVariables(0L)).containsExactly(
            new VariableResponse(1L, "A", "1", 0, null, null, null, null));
    }

    @Test
    void testEmbeddedVariablesMapsInstantFieldsToStrings() {
        Instant createdDate = Instant.parse("2026-01-01T00:00:00Z");
        Instant lastModifiedDate = Instant.parse("2026-01-02T00:00:00Z");
        Variable variable = new Variable(1L, "A", "1", 0, "alice", createdDate, "bob", lastModifiedDate);

        when(embeddedVariableFacade.getEmbeddedVariables(0L)).thenReturn(List.of(variable));

        assertThat(controller.embeddedVariables(0L)).containsExactly(
            new VariableResponse(
                1L, "A", "1", 0, "alice", createdDate.toString(), "bob", lastModifiedDate.toString()));
    }

    @Test
    void testCreateEmbeddedVariableDelegates() {
        Variable variable = new Variable(1L, "A", "1", 0, null, null, null, null);

        when(embeddedVariableFacade.createEmbeddedVariable(0L, "A", "1")).thenReturn(variable);

        assertThat(controller.createEmbeddedVariable(
            0L, new VariableInput("A", "1"))).isEqualTo(
                new VariableResponse(1L, "A", "1", 0, null, null, null, null));
    }

    @Test
    void testDeleteEmbeddedVariableDelegatesAndReturnsTrue() {
        assertThat(controller.deleteEmbeddedVariable(0L, 5L)).isTrue();

        verify(embeddedVariableFacade).deleteEmbeddedVariable(0L, 5L);
    }
}

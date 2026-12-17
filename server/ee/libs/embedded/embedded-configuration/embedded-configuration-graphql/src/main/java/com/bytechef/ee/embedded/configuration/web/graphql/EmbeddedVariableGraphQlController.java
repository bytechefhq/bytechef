/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.platform.variable.facade.EmbeddedVariableFacade;
import com.bytechef.ee.platform.variable.web.graphql.VariableInput;
import com.bytechef.ee.platform.variable.web.graphql.VariableResponse;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class EmbeddedVariableGraphQlController {

    private final EmbeddedVariableFacade embeddedVariableFacade;

    @SuppressFBWarnings("EI")
    EmbeddedVariableGraphQlController(EmbeddedVariableFacade embeddedVariableFacade) {
        this.embeddedVariableFacade = embeddedVariableFacade;
    }

    @QueryMapping
    public List<VariableResponse> embeddedVariables(@Argument long environmentId) {
        return embeddedVariableFacade.getEmbeddedVariables(environmentId)
            .stream()
            .map(VariableResponse::of)
            .toList();
    }

    @MutationMapping
    public VariableResponse createEmbeddedVariable(@Argument long environmentId, @Argument VariableInput input) {
        return VariableResponse.of(
            embeddedVariableFacade.createEmbeddedVariable(environmentId, input.name(), input.value()));
    }

    @MutationMapping
    public VariableResponse updateEmbeddedVariable(
        @Argument long environmentId, @Argument long id, @Argument VariableInput input) {

        return VariableResponse.of(
            embeddedVariableFacade.updateEmbeddedVariable(environmentId, id, input.name(), input.value()));
    }

    @MutationMapping
    public boolean deleteEmbeddedVariable(@Argument long environmentId, @Argument long id) {
        embeddedVariableFacade.deleteEmbeddedVariable(environmentId, id);

        return true;
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.util;

import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.platform.component.definition.ActionContextAware;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowResolver {

    private final ObjectProvider<ConnectedUserWorkflowFacade> connectedUserWorkflowFacadeProvider;
    private final ConnectedUserRunResolver connectedUserRunResolver;

    @SuppressFBWarnings("EI")
    public ConnectedUserWorkflowResolver(
        ConnectedUserRunResolver connectedUserRunResolver,
        ObjectProvider<ConnectedUserWorkflowFacade> connectedUserWorkflowFacadeProvider) {

        this.connectedUserWorkflowFacadeProvider = connectedUserWorkflowFacadeProvider;
        this.connectedUserRunResolver = connectedUserRunResolver;
    }

    public ConnectedUserWorkflowFacade getConnectedUserWorkflowFacade() {
        return connectedUserWorkflowFacadeProvider.getObject();
    }

    public ConnectedUserRun resolveRun(ActionContextAware actionContext) {
        Optional<ConnectedUserRun> connectedUserRunOptional = connectedUserRunResolver.resolve(actionContext);

        if (connectedUserRunOptional.isEmpty()) {
            throw new IllegalStateException(
                "This agent does not run for a connected user, so it cannot use workflows.");
        }

        return connectedUserRunOptional.get();
    }
}

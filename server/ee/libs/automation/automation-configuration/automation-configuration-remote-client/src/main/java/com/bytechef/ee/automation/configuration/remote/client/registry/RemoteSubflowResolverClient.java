/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.registry;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteSubflowResolverClient implements SubflowResolver {

    private static final String CONFIGURATION_APP = "configuration-app";
    private static final String SUBFLOW_RESOLVER = "/remote/subflow-resolver";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteSubflowResolverClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public Subflow resolveSubflow(String workflowUuid, String triggerName, boolean editorEnvironment) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(CONFIGURATION_APP)
                .path(SUBFLOW_RESOLVER + "/resolve-subflow")
                .build(),
            new ResolveSubflowRequest(workflowUuid, triggerName, editorEnvironment), Subflow.class);
    }

    public record ResolveSubflowRequest(String workflowUuid, String triggerName, boolean editorEnvironment) {
    }
}

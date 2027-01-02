/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws;

import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.aws.batch.AwsConnectionSettings;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class AwsTestSupport {

    public static final AwsConnectionSettings CONNECTION_SETTINGS = new AwsConnectionSettings(
        "AKIAIOSFODNN7EXAMPLE", "secret", "us-east-1", null, null);
    public static final RemoteJobKey KEY = new RemoteJobKey("public-100-7", 100L);

    private AwsTestSupport() {
    }

    public static RemoteJobContext context(Map<String, Object> parameters, Duration completionBudget) {
        Map<String, Object> connection = Map.of(
            "accessKeyId", "AKIAIOSFODNN7EXAMPLE", "secretAccessKey", "secret", "region", "us-east-1");

        return new RemoteJobContext(
            new ComponentConnection("aws", 1, 1L, connection, null), Map.of(), null, parameters(parameters),
            1024 * 1024, completionBudget);
    }

    public static Deadline deadline() {
        return Deadline.after(Duration.ofMinutes(1));
    }

    public static Parameters parameters(Map<String, Object> parameters) {
        return ParametersFactory.create(parameters);
    }

    public static TaskRunnerRequest request(String languageId, Map<String, Object> parameters) {
        return new TaskRunnerRequest(
            languageId, "true", List.of(), Map.of(), Map.of(), Map.of(), List.of(), parameters(Map.of()),
            parameters(parameters), null, Map.of(), mock(ActionContext.class));
    }
}

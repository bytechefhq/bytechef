/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.platform.component.runner.remote.RemotePullPolicy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 * @version ee
 */
final class AzureTestSupport {

    static final RemoteJobKey KEY = new RemoteJobKey("public-100-7", 100L);

    private AzureTestSupport() {
    }

    static Map<String, Object> connection() {
        return new HashMap<>(
            Map.of(
                "batchAccountEndpoint", "acme.westeurope.batch.azure.com", "batchAccountKey", key("batch-key"),
                "storageAccountName", "acmestorage", "storageAccountKey", key("storage-key")));
    }

    static RemoteJobContext context() {
        return context(parameters(), connection());
    }

    static RemoteJobContext context(Map<String, Object> parameters, Map<String, Object> connection) {
        return new RemoteJobContext(
            new ComponentConnection("azure", 1, 1L, connection, null), Map.of(), null,
            ParametersFactory.create(parameters), 1024 * 1024, Duration.ofHours(1));
    }

    static Deadline deadline() {
        return Deadline.after(Duration.ofMinutes(1));
    }

    static String key(String value) {
        return Base64.getEncoder()
            .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, Object> parameters() {
        return new HashMap<>(Map.of("container", "staging", "poolId", "linux-pool"));
    }

    static TaskRunnerRequest request(Map<String, Object> parameters) {
        return new TaskRunnerRequest(
            "python", "print(1)", List.of(), Map.of(), Map.of(), Map.of(), List.of(),
            ParametersFactory.create(Map.of()), ParametersFactory.create(parameters), null, Map.of(),
            mock(ActionContext.class));
    }

    static RemoteJobSpec spec(String languageId, String sourceFileName, List<String> interpreter) {
        return new RemoteJobSpec(
            KEY, languageId, sourceFileName, interpreter,
            Map.of("BYTECHEF_OUTPUT_DIR", "/tmp/bytechef/output", "GREETING", "hello world"), "/tmp/bytechef",
            RemotePullPolicy.IF_NOT_PRESENT, ParametersFactory.create(parameters()));
    }
}

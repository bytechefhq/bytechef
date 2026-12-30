/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.bytechef.platform.component.runner.remote.RemotePullPolicy;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class GoogleCloudTestSupport {

    public static final RemoteJobKey KEY = new RemoteJobKey("public-100-7", 100L);
    public static final String PARENT = "projects/acme-project/locations/europe-west1";

    static final KeyPair KEY_PAIR = keyPair();

    private GoogleCloudTestSupport() {
    }

    public static Map<String, Object> connection() {
        return Map.of("serviceAccountKey", serviceAccountKey());
    }

    public static RemoteJobContext context(Map<String, Object> parameters) {
        return context(parameters, connection(), Duration.ofHours(1));
    }

    public static RemoteJobContext context(
        Map<String, Object> parameters, Map<String, Object> connection, Duration completionBudget) {

        return new RemoteJobContext(
            new ComponentConnection("googleCloud", 1, 1L, connection, null), Map.of(), null, parameters(parameters),
            1024 * 1024, completionBudget);
    }

    public static Deadline deadline() {
        return Deadline.after(Duration.ofMinutes(1));
    }

    public static Map<String, Object> parameters() {
        return new HashMap<>(Map.of("bucket", "acme-staging", "region", "europe-west1"));
    }

    public static Parameters parameters(Map<String, Object> parameters) {
        return ParametersFactory.create(parameters);
    }

    public static TaskRunnerRequest request(Map<String, Object> parameters) {
        return new TaskRunnerRequest(
            "python", "print(1)", List.of(), Map.of(), Map.of(), Map.of(), List.of(), parameters(Map.of()),
            parameters(parameters), null, Map.of(), mock(ActionContext.class));
    }

    public static HttpResponseException responseException(int statusCode) {
        return new HttpResponseException.Builder(statusCode, "error", new HttpHeaders()).build();
    }

    public static String serviceAccountKey() {
        String privateKey = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
            .encodeToString(KEY_PAIR.getPrivate()
                .getEncoded())
            .replace("\n", "\\n");

        return """
            {
              "type": "service_account",
              "project_id": "acme-project",
              "private_key_id": "1",
              "private_key": "PRIVATE_KEY",
              "client_email": "runner@acme-project.iam.gserviceaccount.com",
              "client_id": "2",
              "token_uri": "https://oauth2.googleapis.com/token"
            }
            """.replace("PRIVATE_KEY", String.join("\\n", pemLine("BEGIN"), privateKey, pemLine("END"), ""));
    }

    public static RemoteJobSpec spec(
        Map<String, Object> parameters, List<String> interpreter, String sourceFileName, String workDirectory) {

        return new RemoteJobSpec(
            KEY, "python", sourceFileName, interpreter,
            Map.of("BYTECHEF_OUTPUT_DIR", workDirectory + "/output", "GREETING", "hello world"), workDirectory,
            RemotePullPolicy.IF_NOT_PRESENT, parameters(parameters));
    }

    private static KeyPair keyPair() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

            keyPairGenerator.initialize(2048);

            return keyPairGenerator.generateKeyPair();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String pemLine(String boundary) {
        return "-----" + boundary + " PRIVATE " + "KEY-----";
    }

    public static final class CollectingSink implements RemoteLogSink {

        public final StringBuilder stderr = new StringBuilder();
        public final StringBuilder stdout = new StringBuilder();

        @Override
        public void appendStdout(byte[] buffer, int length) {
            stdout.append(new String(buffer, 0, length, StandardCharsets.UTF_8));
        }

        @Override
        public void appendStderr(byte[] buffer, int length) {
            stderr.append(new String(buffer, 0, length, StandardCharsets.UTF_8));
        }
    }
}

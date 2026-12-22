/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.vm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.ee.platform.component.runner.azure.vm.RestAzureVirtualMachineOperations.Endpoints;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.bytechef.platform.component.runner.remote.RemotePullPolicy;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Runs the backend against a local server in place of the resource manager, the login and the storage account.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AzureVirtualMachineTaskRunnerBackendTest {

    private static final String ID = "00000000-0000-0000-0000-000000000001";
    private static final RemoteJobKey KEY = new RemoteJobKey("public-100-7", 100L);
    private static final String MACHINES =
        "/subscriptions/" + ID + "/resourceGroups/acme-rg/providers/Microsoft.Compute/virtualMachines";
    private static final String SUBNET_ID = "/subscriptions/" + ID +
        "/resourceGroups/net/providers/Microsoft.Network/virtualNetworks/main/subnets/tasks";

    private final Map<String, byte[]> blobs = new ConcurrentHashMap<>();
    private final Map<String, Answer> failures = new HashMap<>();
    private final Map<String, Map<String, Object>> resources = new TreeMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final StringBuilder stderr = new StringBuilder();
    private final Map<String, Object> parameters = new HashMap<>(
        Map.of(
            "completionCheckInterval", "PT0.01S", "container", "staging", "region", "westeurope", "resourceGroup",
            "acme-rg", "subnetId", SUBNET_ID));

    private AzureVirtualMachineTaskRunnerBackend backend;
    private String endpoint;
    private HttpServer httpServer;

    @BeforeEach
    void beforeEach() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", this::handle);
        httpServer.start();

        endpoint = "http://localhost:" + httpServer.getAddress()
            .getPort();

        Endpoints endpoints = new Endpoints(endpoint + "/login", endpoint);

        backend = new AzureVirtualMachineTaskRunnerBackend(
            (connectionSettings, runnerSettings) -> runnerSettings.machineName() == null
                ? new RestAzureVirtualMachineOperations(
                    connectionSettings, runnerSettings, endpoints, Clock.systemUTC(), Duration.ofMillis(1))
                : new RestAzureRunCommandOperations(
                    connectionSettings, runnerSettings, endpoints, Clock.systemUTC(), Duration.ofMillis(1),
                    Duration.ofMillis(1)),
            Duration.ofMillis(1));
    }

    @AfterEach
    void afterEach() {
        httpServer.stop(0);
    }

    @Test
    void testValidateAcceptsTheDefaultsAndAnExistingMachineWithoutANetwork() {
        validate(connection("https://acme.blob.core.windows.net"));

        parameters.keySet()
            .removeAll(List.of("region", "subnetId"));

        assertThatThrownBy(() -> validate(connection("https://acme.blob.core.windows.net")))
            .hasMessageContaining("a region such as westeurope");

        parameters.put("machineName", "tools");

        validate(connection("https://acme.blob.core.windows.net"));
    }

    @ParameterizedTest
    @CsvSource({
        "container,X", "region,West Europe", "resourceGroup,a/b", "subnetId,subnet-1", "machineSize,big",
        "image,ubuntu", "identityId,me", "diskSize,0", "machineCleanup,BURN", "machineName,a/b"
    })
    void testValidateRefusesAnUnusableParameter(String name, String value) {
        parameters.put(name, value);

        assertThatThrownBy(() -> validate(connection("https://acme.blob.core.windows.net")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("azure-virtual-machine");
    }

    @ParameterizedTest
    @CsvSource({
        "tenantId,tenant ID", "clientId,client ID", "clientSecret,client secret", "subscriptionId,subscription ID",
        "storageAccountName,storage account name"
    })
    void testValidateNamesWhatTheConnectionLacks(String name, String label) {
        Map<String, Object> connection = connection("https://acme.blob.core.windows.net");

        connection.put(name, "");

        assertThatThrownBy(() -> validate(connection)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(label);
    }

    @Test
    void testSubmitCreatesAMachineWhosePartsGoWithIt() throws Exception {
        parameters.put(
            "identityId",
            "/subscriptions/x/resourceGroups/y/providers/Microsoft.ManagedIdentity/userAssignedIdentities/z");
        parameters.put("diskSize", 64);

        RemoteJobHandle handle = submit();

        Map<String, Object> machine = resources.get(MACHINES + "/" + handle.id());

        assertThat(at(machine, "location")).isEqualTo("westeurope");
        assertThat(at(machine, "tags", "bytechef-key")).asString()
            .hasSize(32);
        assertThat(at(machine, "identity", "type")).isEqualTo("UserAssigned");
        assertThat(at(machine, "properties", "hardwareProfile", "vmSize")).isEqualTo("Standard_B2s_v2");
        assertThat(at(machine, "properties", "storageProfile", "imageReference", "offer"))
            .isEqualTo("ubuntu-24_04-lts");
        assertThat(at(machine, "properties", "storageProfile", "osDisk", "deleteOption")).isEqualTo("Delete");
        assertThat(at(machine, "properties", "storageProfile", "osDisk", "diskSizeGB")).isEqualTo(64);
        assertThat(JsonUtils.write(at(machine, "properties", "networkProfile"))).contains(
            SUBNET_ID, "\"publicIPAddressConfiguration\"")
            .doesNotContain("Detach");
        assertThat(at(machine, "properties", "osProfile", "computerName")).isEqualTo(handle.id());
        assertThat(JsonUtils.write(at(machine, "properties", "osProfile"))).contains("\"keyData\":\"ssh-rsa AAAAB3Nza");

        String startupScript = new String(
            Base64.getDecoder()
                .decode(String.valueOf(at(machine, "properties", "osProfile", "customData"))),
            StandardCharsets.UTF_8);

        assertThat(startupScript).startsWith("#!/bin/sh\n")
            .contains("/run.sh?sp=r&", "shutdown -h +71");
        assertThat(blob(handle, "run.sh")).contains("--header 'x-ms-blob-type: BlockBlob'", "/output.tar?sp=cw&");
        assertThat(requests.getFirst()).isEqualTo("PUT /staging/bytechef/" + handle.id() + "/input.tar");
        assertThat(requests).filteredOn(request -> request.contains("/oauth2/"))
            .containsExactly("POST /login/" + ID + "/oauth2/v2.0/token");
    }

    @Test
    void testAnImageMayBeOneOfTheUsersOwn() throws Exception {
        parameters.putAll(
            Map.of("assignPublicIp", false, "image", "/subscriptions/x/providers/Microsoft.Compute/images/tools"));

        Map<String, Object> machine = resources.get(MACHINES + "/" + submit().id());

        assertThat(at(machine, "properties", "storageProfile", "imageReference")).isEqualTo(
            Map.of("id", "/subscriptions/x/providers/Microsoft.Compute/images/tools"));
        assertThat(JsonUtils.write(machine)).doesNotContain("publicIPAddressConfiguration");
    }

    @Test
    void testARefusedMachineIsReportedWithAzuresMessageAndCleanedUp() {
        failures.put(
            "PUT " + MACHINES, new Answer(
                409, "{\"error\": {\"code\": \"OperationNotAllowed\", \"message\": \"Over the quota.\"}}"));

        assertThatThrownBy(this::submit).isInstanceOf(IllegalStateException.class)
            .hasMessage(
                "The azure-virtual-machine runner failed while starting the machine: OperationNotAllowed: " +
                    "Over the quota. (HTTP 409)");
        assertThat(requests).anyMatch(request -> request.startsWith("DELETE " + MACHINES));
        assertThat(blobs).isEmpty();
    }

    @Test
    void testARefusedLoginIsReported() {
        failures.put(
            "POST /login", new Answer(
                401, "{\"error\": \"invalid_client\", \"error_description\": \"The secret expired.\\nTrace\"}"));

        assertThatThrownBy(this::submit).hasMessageEndingWith("invalid_client: The secret expired. (HTTP 401)");
    }

    @Test
    void testARunIsFoundFollowedAndDeleted() throws Exception {
        RemoteJobHandle handle = submit();

        state(handle, "Creating", null);

        assertThat(backend.find(KEY, context())).contains(handle);
        assertThat(backend.find(new RemoteJobKey("public-100-8", 100L), context())).isEmpty();

        blobs.put("/staging/bytechef/" + handle.id() + "/exit", "0".getBytes(StandardCharsets.UTF_8));

        assertThat(await(handle)).isEqualTo(RemoteJobExit.of(0));

        backend.cleanup(handle, CleanupMode.DELETE, context());

        assertThat(resources).isEmpty();
        assertThat(blobs).isEmpty();
    }

    @Test
    void testAMachineAzureCannotAllocateShowsWhy() throws Exception {
        RemoteJobHandle handle = submit();

        state(handle, "Failed", null, Map.of("code", "ProvisioningState/failed/AllocationFailed", "message", "Full."));

        assertThat(await(handle).reason()).endsWith("provisioning failed, AllocationFailed: Full.");
    }

    @Test
    void testAMachineThatSwitchedItselfOffShowsItsConsole() throws Exception {
        RemoteJobHandle handle = submit();

        state(handle, "Succeeded", "stopped");

        assertThat(await(handle).reason()).endsWith("provisioning succeeded, power stopped");
        assertThat(stderr).contains("curl: not found");
    }

    @ParameterizedTest
    @CsvSource({
        "Creating,stopped,STARTING", "Creating,running,RUNNING", "Failed,running,RUNNING",
        "Succeeded,starting,STARTING",
        "Succeeded,deallocated,ENDED", "Deleting,running,ENDED"
    })
    void testStates(String provisioningState, String powerState, String state) {
        Map<String, Object> machine = Map.of(
            "properties",
            Map.of(
                "instanceView", Map.of("statuses", List.of(Map.of("code", "PowerState/" + powerState))),
                "provisioningState", provisioningState));

        assertThat(RestAzureVirtualMachineOperations.virtualMachine("m-1", machine)
            .state()).hasToString(state);
    }

    @Test
    void testAStoppedMachineNoLongerCosts() throws Exception {
        parameters.put("machineCleanup", "STOP");

        RemoteJobHandle handle = submit();

        backend.cleanup(handle, CleanupMode.DELETE, context());

        assertThat(requests).contains("POST " + MACHINES + "/" + handle.id() + "/deallocate");
        assertThat(resources).hasSize(1);
        assertThat(blobs).isEmpty();
    }

    @Test
    void testTheMachineOfAnEndedTaskWhoseResultsStayNoLongerCosts() throws Exception {
        RemoteJobHandle handle = submit();

        state(handle, "Succeeded", "running");

        String deallocation = "POST " + MACHINES + "/" + handle.id() + "/deallocate";

        backend.cleanup(handle, CleanupMode.DETACH, context());

        assertThat(requests).doesNotContain(deallocation);

        blobs.put("/staging/bytechef/" + handle.id() + "/exit", "0".getBytes(StandardCharsets.UTF_8));

        backend.cleanup(handle, CleanupMode.DETACH, context());

        assertThat(requests).contains(deallocation);
        assertThat(backend.find(KEY, context())).contains(handle);
    }

    @Test
    void testAnExistingMachineIsStartedAndRunsTheTaskAsACommand() throws Exception {
        String machine = MACHINES + "/tools";

        parameters.put("machineName", "tools");

        assertThatThrownBy(this::submit).hasMessageContaining(
            "there is no virtual machine tools in the resource group acme-rg");

        resources.put(machine, machine("Succeeded", "deallocated", "northeurope"));

        RemoteJobHandle handle = submit();

        String command = machine + "/runCommands/" + handle.id();

        assertThat(requests).contains("POST " + machine + "/start");
        assertThat(at(resources.get(command), "location")).isEqualTo("northeurope");
        assertThat(at(resources.get(command), "properties", "asyncExecution")).isEqualTo(true);
        assertThat(at(resources.get(command), "properties", "timeoutInSeconds")).isEqualTo(4200);
        assertThat(at(resources.get(command), "properties", "source", "script")).asString()
            .contains("/var/lib/bytechef/" + handle.id())
            .doesNotContain("shutdown");
        assertThat(backend.find(KEY, context())).contains(handle);

        resources.put(
            command, Map.of(
                "properties",
                Map.of(
                    "instanceView", Map.of("error", "sh: tar: not found", "executionState", "Failed"),
                    "provisioningState", "Succeeded")));

        assertThat(await(handle).reason()).endsWith("provisioning Succeeded, execution Failed");
        assertThat(stderr).contains("tar: not found");

        backend.cleanup(handle, CleanupMode.KILL_AND_DELETE, context());

        assertThat(resources).containsOnlyKeys(machine);
    }

    private static Object at(Map<?, ?> map, String... path) {
        Object value = map;

        for (String name : path) {
            value = ((Map<?, ?>) value).get(name);
        }

        return value;
    }

    private RemoteJobExit await(RemoteJobHandle handle) throws InterruptedException {
        RemoteLogSink sink = new RemoteLogSink() {

            @Override
            public void appendStdout(byte[] buffer, int length) {
                throw new IllegalStateException("The runner has no live output");
            }

            @Override
            public void appendStderr(byte[] buffer, int length) {
                stderr.append(new String(buffer, 0, length, StandardCharsets.UTF_8));
            }
        };

        return backend.await(handle, deadline(), deadline(), sink, context());
    }

    private String blob(RemoteJobHandle handle, String name) {
        return new String(blobs.get("/staging/bytechef/" + handle.id() + "/" + name), StandardCharsets.UTF_8);
    }

    private static Map<String, Object> connection(String storageEndpoint) {
        return new HashMap<>(
            Map.of(
                "clientId", ID, "clientSecret", "s&cret", "storageAccountKey",
                Base64.getEncoder()
                    .encodeToString("key".getBytes(StandardCharsets.UTF_8)),
                "storageAccountName", "acmestorage", "storageEndpoint", storageEndpoint, "subscriptionId", ID,
                "tenantId", ID));
    }

    private RemoteJobContext context() {
        return context(connection(endpoint));
    }

    private RemoteJobContext context(Map<String, Object> connection) {
        return new RemoteJobContext(
            new ComponentConnection("azure", 1, 1L, connection, null), Map.of(), null,
            ParametersFactory.create(parameters), 1024 * 1024, Duration.ofHours(1));
    }

    private static Deadline deadline() {
        return Deadline.after(Duration.ofMinutes(1));
    }

    private void handle(HttpExchange httpExchange) throws IOException {
        String method = httpExchange.getRequestMethod();
        String path = httpExchange.getRequestURI()
            .getPath();
        byte[] body = httpExchange.getRequestBody()
            .readAllBytes();

        requests.add(method + " " + path);

        boolean management = path.startsWith("/subscriptions/");

        Answer answer = failures.entrySet()
            .stream()
            .filter(entry -> (method + " " + path).startsWith(entry.getKey()))
            .map(Map.Entry::getValue)
            .findFirst()
            .orElseGet(() -> management ? manage(method, path, body) : answer(method, path, body));

        if (management && !"Bearer token-1".equals(httpExchange.getRequestHeaders()
            .getFirst("Authorization"))) {

            answer = new Answer(401, "");
        }

        byte[] bytes = answer.body()
            .getBytes(StandardCharsets.UTF_8);

        httpExchange.sendResponseHeaders(answer.status(), bytes.length == 0 || "HEAD".equals(method)
            ? -1 : bytes.length);

        if (bytes.length > 0 && !"HEAD".equals(method)) {
            httpExchange.getResponseBody()
                .write(bytes);
        }

        httpExchange.close();
    }

    private Answer answer(String method, String path, byte[] body) {
        if (path.startsWith("/login/")) {
            assertThat(new String(body, StandardCharsets.UTF_8)).contains("client_secret=s%26cret");

            return new Answer(200, "{\"access_token\": \"token-1\", \"expires_in\": 3599}");
        }

        if ("/console".equals(path)) {
            return new Answer(200, "sh: curl: not found");
        }

        switch (method) {
            case "PUT" -> blobs.put(path, body);
            case "DELETE" -> blobs.remove(path);
            default -> {
                byte[] bytes = blobs.get(path);

                return bytes == null ? new Answer(404, "") : new Answer(200, new String(bytes, StandardCharsets.UTF_8));
            }
        }

        return new Answer(201, "");
    }

    private Answer manage(String method, String path, byte[] body) {
        if ("PUT".equals(method)) {
            resources.put(path, new HashMap<>(JsonUtils.readMap(new String(body, StandardCharsets.UTF_8))));

            return new Answer(201, "{}");
        }

        if ("DELETE".equals(method)) {
            return new Answer(resources.remove(path) == null ? 404 : 202, "");
        }

        if (path.endsWith("/start")) {
            resources.put(
                path.substring(0, path.length() - "/start".length()), machine("Succeeded", "running", "northeurope"));
        }

        if (path.endsWith("/retrieveBootDiagnosticsData")) {
            return new Answer(200, JsonUtils.write(Map.of("serialConsoleLogBlobUri", endpoint + "/console?sig=x")));
        }

        if ("POST".equals(method)) {
            return new Answer(202, "");
        }

        if (path.endsWith("/virtualMachines") || path.endsWith("/runCommands")) {
            return new Answer(200, JsonUtils.write(Map.of("value", list(path))));
        }

        Map<String, Object> resource = resources.get(path);

        return resource == null ? new Answer(404, "") : new Answer(200, JsonUtils.write(resource));
    }

    private List<Map<String, Object>> list(String path) {
        List<Map<String, Object>> values = new ArrayList<>();

        resources.forEach((resourcePath, resource) -> {
            String name = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);

            if (resourcePath.equals(path + "/" + name)) {
                Map<String, Object> value = new HashMap<>(resource);

                value.put("name", name);

                values.add(value);
            }
        });

        return values;
    }

    private static Map<String, Object> machine(String provisioningState, String powerState, String location) {
        return Map.of(
            "location", location, "properties",
            Map.of(
                "instanceView", Map.of("statuses", List.of(Map.of("code", "PowerState/" + powerState))),
                "provisioningState", provisioningState));
    }

    @SafeVarargs
    private void state(
        RemoteJobHandle handle, String provisioningState, String powerState, Map<String, Object>... statuses) {

        List<Map<String, Object>> allStatuses = new ArrayList<>(List.of(statuses));

        if (powerState != null) {
            allStatuses.add(Map.of("code", "PowerState/" + powerState));
        }

        resources.get(MACHINES + "/" + handle.id())
            .put(
                "properties",
                Map.of(
                    "instanceView", Map.of("statuses", allStatuses), "provisioningState", provisioningState,
                    "timeCreated", "2026-01-01T00:00:00.1234567+00:00"));
    }

    private RemoteJobHandle submit() throws InterruptedException {
        String workDirectory = backend.getRemoteWorkingDirectory(KEY, ParametersFactory.create(parameters));

        RemoteJobSpec spec = new RemoteJobSpec(
            KEY, "python", "script.py", List.of("python3"), Map.of("GREETING", "hello"), workDirectory,
            RemotePullPolicy.IF_NOT_PRESENT, ParametersFactory.create(parameters));

        return backend.submit(spec, new ByteArrayInputStream(new byte[] {
            1
        }), deadline(), context());
    }

    private void validate(Map<String, Object> connection) {
        TaskRunnerRequest request = new TaskRunnerRequest(
            "python", "print(1)", List.of(), Map.of(), Map.of(), Map.of(), List.of(),
            ParametersFactory.create(Map.of()), ParametersFactory.create(parameters), null, Map.of(),
            mock(ActionContext.class));

        backend.validate(request, context(connection));
    }

    private record Answer(int status, String body) {
    }
}

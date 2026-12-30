/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.vm;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureBlobStorage;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureConnectionSettings;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureHttpClient;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureHttpClient.AzureCall;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineScript.Transfer;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Azure's resource manager, called as the connection's service principal.
 *
 * @author Ivica Cardic
 * @version ee
 */
class RestAzureVirtualMachineOperations implements VirtualMachineOperations {

    static final Endpoints PUBLIC_CLOUD = new Endpoints(
        "https://login.microsoftonline.com", "https://management.azure.com");

    private static final String API_VERSION = "api-version=2025-04-01";
    private static final int MAX_CONSOLE_BYTES = 1024 * 1024;
    private static final int MAX_PAGES = 100;
    private static final String POWER_STATE = "PowerState/";
    private static final String PROVISIONING_STATE = "ProvisioningState/";
    private static final Duration TOKEN_MARGIN = Duration.ofMinutes(5);

    private final AzureBlobStorage blobStorage;
    private final Clock clock;
    private final AzureConnectionSettings connectionSettings;
    private final Endpoints endpoints;
    private final AzureHttpClient httpClient;
    protected final AzureVirtualMachineRunnerSettings runnerSettings;

    @Nullable
    private Token token;

    RestAzureVirtualMachineOperations(
        AzureConnectionSettings connectionSettings, AzureVirtualMachineRunnerSettings runnerSettings) {

        this(connectionSettings, runnerSettings, PUBLIC_CLOUD, Clock.systemUTC(), Duration.ofSeconds(1));
    }

    RestAzureVirtualMachineOperations(
        AzureConnectionSettings connectionSettings, AzureVirtualMachineRunnerSettings runnerSettings,
        Endpoints endpoints, Clock clock, Duration retryDelay) {

        this.clock = clock;
        this.connectionSettings = connectionSettings;
        this.endpoints = endpoints;
        this.httpClient = new AzureHttpClient(retryDelay);
        this.blobStorage = new AzureBlobStorage(connectionSettings, httpClient, clock);
        this.runnerSettings = runnerSettings;
    }

    @Override
    public void putObject(String key, Path file) throws IOException {
        call(() -> {
            blobStorage.putBlob(runnerSettings.container(), key, file);

            return true;
        });
    }

    @Override
    public @Nullable InputStream getObject(String key) throws IOException {
        return call(() -> blobStorage.getBlob(runnerSettings.container(), key));
    }

    @Override
    public boolean objectExists(String key) throws IOException {
        return Boolean.TRUE.equals(call(() -> blobStorage.blobExists(runnerSettings.container(), key)));
    }

    @Override
    public void deleteObject(String key) throws IOException {
        call(() -> {
            blobStorage.deleteBlob(runnerSettings.container(), key);

            return true;
        });
    }

    @Override
    public String signGetUrl(String key, Duration validity) {
        return blobStorage.signedBlobUrl(runnerSettings.container(), key, "r", validity);
    }

    @Override
    public String signPutUrl(String key, Duration validity) {
        return blobStorage.signedBlobUrl(runnerSettings.container(), key, "cw", validity);
    }

    @Override
    public Transfer transfer() {
        return Transfer.curl(Map.of("x-ms-blob-type", "BlockBlob"));
    }

    /**
     * Azure answers before the machine exists. What goes wrong after that is in the machine's state.
     */
    @Override
    public String createMachine(VirtualMachineRequest request, Deadline deadline)
        throws IOException, InterruptedException {

        boolean created = false;

        try {
            send("PUT", machineUri(request.name(), "", ""), AzureVirtualMachineFactory.create(request, runnerSettings));

            created = true;

            return request.name();
        } finally {
            if (!created) {
                boolean interrupted = Thread.interrupted();

                try {
                    deleteMachine(request.name());
                } finally {
                    if (interrupted) {
                        Thread.currentThread()
                            .interrupt();
                    }
                }
            }
        }
    }

    @Override
    public @Nullable VirtualMachine getMachine(String id) throws IOException {
        String body = call(
            () -> AzureHttpClient.orNull(
                () -> send("GET", machineUri(id, "", "&$expand=instanceView"), null)));

        return body == null ? null : virtualMachine(id, JsonUtils.readMap(body));
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) throws IOException {
        List<VirtualMachine> virtualMachines = new ArrayList<>();

        for (String name : findNames(machineUri("", "", ""), VirtualMachineNames.keyHash(key))) {
            // The list has no power states.
            VirtualMachine virtualMachine = getMachine(name);

            if (virtualMachine != null) {
                virtualMachines.add(virtualMachine);
            }
        }

        return virtualMachines;
    }

    @Override
    public void deleteMachine(String id) throws IOException {
        call(() -> AzureHttpClient.orNull(() -> send("DELETE", machineUri(id, "", "&forceDeletion=true"), null)));
    }

    @Override
    public String readConsole(String id) throws IOException {
        String body = call(
            () -> AzureHttpClient.orNull(
                () -> send("POST", machineUri(id, "/retrieveBootDiagnosticsData", ""), null)));

        if (body == null) {
            return "";
        }

        String consoleUri = text(JsonUtils.readMap(body), "serialConsoleLogBlobUri");

        if (consoleUri.isEmpty()) {
            return "";
        }

        // The address is signed; the token is not for it.
        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(consoleUri))
            .timeout(AzureHttpClient.REQUEST_TIMEOUT)
            .GET()
            .build();

        try (InputStream inputStream = call(() -> AzureHttpClient.orNull(() -> httpClient.send(() -> httpRequest)))) {
            return inputStream == null
                ? "" : new String(inputStream.readNBytes(MAX_CONSOLE_BYTES), StandardCharsets.UTF_8);
        }
    }

    @Override
    public void close() {
        httpClient.close();
    }

    /**
     * Gives up the machine's hardware, which Azure bills for as long as a machine is only switched off.
     */
    @Override
    public void stopMachine(String id) throws IOException {
        call(() -> AzureHttpClient.orNull(() -> send("POST", machineUri(id, "/deallocate", ""), null)));
    }

    protected List<String> findNames(URI listUri, String keyTag) throws IOException {
        List<String> names = new ArrayList<>();
        URI uri = listUri;

        for (int page = 0; page < MAX_PAGES; page++) {
            URI pageUri = uri;

            Map<String, ?> body = JsonUtils.readMap(call(() -> send("GET", pageUri, null)));

            for (Map<?, ?> machine : maps(body.get("value"))) {
                if (machine.get("tags") instanceof Map<?, ?> tags &&
                    keyTag.equals(tags.get(AzureVirtualMachineFactory.KEY_TAG))) {

                    names.add(text(machine, "name"));
                }
            }

            String nextLink = text(body, "nextLink");

            if (nextLink.isEmpty()) {
                break;
            }

            if (!nextLink.startsWith(endpoints.management() + "/")) {
                throw new IOException("Azure's list of machines continues at another address");
            }

            uri = URI.create(nextLink);
        }

        return names;
    }

    protected URI machineUri(String name, String action, String query) {
        String path = "/subscriptions/%s/resourceGroups/%s/providers/Microsoft.Compute/virtualMachines".formatted(
            connectionSettings.subscriptionId(), runnerSettings.resourceGroup());

        return URI.create(
            endpoints.management() + path + (name.isEmpty() ? "" : "/" + name) + action + "?" + API_VERSION + query);
    }

    protected String send(String method, URI uri, @Nullable Map<String, ?> body)
        throws IOException, InterruptedException {

        String accessToken = accessToken();

        BodyPublisher bodyPublisher = body == null
            ? BodyPublishers.noBody() : BodyPublishers.ofString(JsonUtils.write(body), StandardCharsets.UTF_8);

        HttpRequest httpRequest = HttpRequest.newBuilder(uri)
            .timeout(AzureHttpClient.REQUEST_TIMEOUT)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer " + accessToken)
            .header("Content-Type", "application/json")
            .method(method, bodyPublisher)
            .build();

        try (InputStream inputStream = httpClient.send(() -> httpRequest)) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String accessToken() throws IOException, InterruptedException {
        Instant now = clock.instant();
        Token currentToken = token;

        if (currentToken != null && now.isBefore(currentToken.expiresAt())) {
            return currentToken.value();
        }

        Map<String, String> form = Map.of(
            "client_id", connectionSettings.clientId(), "client_secret", connectionSettings.clientSecret(),
            "grant_type", "client_credentials", "scope", endpoints.management() + "/.default");

        String formBody = form.entrySet()
            .stream()
            .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
            .collect(Collectors.joining("&"));

        URI uri = URI.create(endpoints.login() + "/" + connectionSettings.tenantId() + "/oauth2/v2.0/token");

        HttpRequest httpRequest = HttpRequest.newBuilder(uri)
            .timeout(AzureHttpClient.REQUEST_TIMEOUT)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(BodyPublishers.ofString(formBody))
            .build();

        Map<String, ?> answer;

        try (InputStream inputStream = httpClient.send(() -> httpRequest, true)) {
            answer = JsonUtils.readMap(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
        }

        long validSeconds = answer.get("expires_in") instanceof Number number ? number.longValue() : 0;

        Token newToken = new Token(
            text(answer, "access_token"), now.plusSeconds(validSeconds)
                .minus(TOKEN_MARGIN));

        token = newToken;

        return newToken.value();
    }

    @Nullable
    protected static <T> T call(AzureCall<T> azureCall) throws IOException {
        try {
            return azureCall.execute();
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            InterruptedIOException interruptedIOException = new InterruptedIOException("Interrupted");

            interruptedIOException.initCause(exception);

            throw interruptedIOException;
        }
    }

    private static List<Map<?, ?>> maps(@Nullable Object value) {
        List<Map<?, ?>> maps = new ArrayList<>();

        if (value instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> map) {
                    maps.add(map);
                }
            }
        }

        return maps;
    }

    /**
     * A machine that is still being created may show any power state. One whose image never confirms that it has booted
     * is marked as failed while it runs.
     */
    private static State state(String provisioningState, String powerState) {
        if ("deleting".equals(provisioningState)) {
            return State.ENDED;
        }

        if ("creating".equals(provisioningState)) {
            return "running".equals(powerState) ? State.RUNNING : State.STARTING;
        }

        return switch (powerState) {
            case "running" -> State.RUNNING;
            case "starting" -> State.STARTING;
            case "" -> "failed".equals(provisioningState) ? State.ENDED : State.STARTING;
            default -> State.ENDED;
        };
    }

    protected static String text(Map<?, ?> map, String name) {
        Object value = map.get(name);

        return value == null ? "" : value.toString();
    }

    protected static VirtualMachine virtualMachine(String name, Map<String, ?> machine) {
        Map<?, ?> properties = machine.get("properties") instanceof Map<?, ?> map ? map : Map.of();
        Map<?, ?> instanceView = properties.get("instanceView") instanceof Map<?, ?> map ? map : Map.of();

        String provisioningState = text(properties, "provisioningState").toLowerCase(Locale.ROOT);
        String powerState = "";
        StringBuilder reason = new StringBuilder("provisioning " + provisioningState);

        for (Map<?, ?> status : maps(instanceView.get("statuses"))) {
            String code = text(status, "code");
            String message = text(status, "message");

            if (code.startsWith(POWER_STATE)) {
                powerState = code.substring(POWER_STATE.length())
                    .toLowerCase(Locale.ROOT);

                reason.append(", power ")
                    .append(powerState);
            } else if (code.startsWith(PROVISIONING_STATE) && !message.isEmpty()) {
                reason.append(", ")
                    .append(code.substring(code.lastIndexOf('/') + 1))
                    .append(": ")
                    .append(message);
            }
        }

        String timeCreated = text(properties, "timeCreated");

        Instant createdAt = timeCreated.isEmpty()
            ? null : OffsetDateTime.parse(timeCreated)
                .toInstant();

        return new VirtualMachine(
            name, VirtualMachineNames.stagingPrefix(name), createdAt, state(provisioningState, powerState),
            reason.toString());
    }

    /**
     * @param login      where the service principal gets its token
     * @param management the resource manager
     */
    record Endpoints(String login, String management) {
    }

    private record Token(String value, Instant expiresAt) {
    }
}

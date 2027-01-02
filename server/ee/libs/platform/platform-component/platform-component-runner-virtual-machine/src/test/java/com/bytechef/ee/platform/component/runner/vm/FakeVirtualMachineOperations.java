/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
class FakeVirtualMachineOperations implements VirtualMachineOperations {

    final List<String> calls = new ArrayList<>();
    final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    final List<VirtualMachine> virtualMachines = new ArrayList<>();
    String console = "";
    @Nullable
    IOException createFailure;
    int outages;
    @Nullable
    Runnable onGetMachine;
    @Nullable
    VirtualMachineRequest request;

    @Override
    public void putObject(String key, Path file) throws IOException {
        objects.put(key, Files.readAllBytes(file));
    }

    void putText(String key, String text) {
        objects.put(key, text.getBytes(StandardCharsets.UTF_8));
    }

    String text(String key) {
        return new String(objects.get(key), StandardCharsets.UTF_8);
    }

    @Override
    public @Nullable InputStream getObject(String key) {
        byte[] bytes = objects.get(key);

        return bytes == null ? null : new ByteArrayInputStream(bytes);
    }

    @Override
    public boolean objectExists(String key) {
        return objects.containsKey(key);
    }

    @Override
    public void deleteObject(String key) {
        objects.remove(key);
    }

    @Override
    public String signGetUrl(String key, Duration validity) {
        return "https://storage.example/" + key + "?method=GET&validity=" + validity;
    }

    @Override
    public String signPutUrl(String key, Duration validity) {
        return "https://storage.example/" + key + "?method=PUT&validity=" + validity;
    }

    @Override
    public String createMachine(VirtualMachineRequest request, Deadline deadline) throws IOException {
        if (createFailure != null) {
            throw createFailure;
        }

        this.request = request;

        return request.name();
    }

    @Override
    public @Nullable VirtualMachine getMachine(String id) throws IOException {
        if (outages > 0) {
            outages--;

            throw new IOException("no answer");
        }

        if (onGetMachine != null) {
            onGetMachine.run();
        }

        return virtualMachines.stream()
            .filter(virtualMachine -> id.equals(virtualMachine.id()))
            .findFirst()
            .orElse(null);
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) {
        return List.copyOf(virtualMachines);
    }

    @Override
    public void deleteMachine(String id) {
        calls.add("delete " + id);
    }

    @Override
    public void stopMachine(String id) {
        calls.add("stop " + id);
    }

    @Override
    public String readConsole(String id) {
        return console;
    }

    @Override
    public void close() {
        calls.add("close");
    }
}

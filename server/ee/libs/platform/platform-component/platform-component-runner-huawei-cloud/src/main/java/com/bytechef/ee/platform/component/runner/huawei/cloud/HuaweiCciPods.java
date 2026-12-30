/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Reads what the API says about a pod.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class HuaweiCciPods {

    private static final Set<String> FATAL_WAITING_REASONS = Set.of(
        "ErrImagePull", "ImagePullBackOff", "InvalidImageName", "CreateContainerConfigError", "CreateContainerError");
    private static final String MESSAGE = "message";
    private static final String REASON = "reason";

    private HuaweiCciPods() {
    }

    static List<Map<?, ?>> maps(@Nullable Object value) {
        List<Map<?, ?>> maps = new ArrayList<>();

        if (value instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> itemMap) {
                    maps.add(itemMap);
                }
            }
        }

        return maps;
    }

    static String text(Map<?, ?> map, String name) {
        Object value = map.get(name);

        return value == null ? "" : value.toString();
    }

    /**
     * A pod whose code was killed keeps the container that waits for it, so one failed container ends the pod here.
     */
    static VirtualMachine virtualMachine(Map<?, ?> pod) {
        Map<?, ?> metadata = map(pod, "metadata");
        Map<?, ?> status = map(pod, "status");

        String phase = text(status, "phase");
        List<String> reasons = new ArrayList<>();

        reasons.add("phase " + phase);

        addReason(reasons, "", text(status, REASON), text(status, MESSAGE));

        for (Map<?, ?> condition : maps(status.get("conditions"))) {
            if ("PodScheduled".equals(text(condition, "type")) && "False".equals(text(condition, "status"))) {
                addReason(reasons, "", text(condition, REASON), text(condition, MESSAGE));
            }
        }

        List<Map<?, ?>> containerStatuses = maps(status.get("initContainerStatuses"));

        containerStatuses.addAll(maps(status.get("containerStatuses")));

        boolean failed = metadata.get("deletionTimestamp") != null;

        for (Map<?, ?> containerStatus : containerStatuses) {
            failed |= addContainer(reasons, containerStatus);
        }

        State state = switch (phase) {
            case "Failed", "Succeeded" -> State.ENDED;
            case "Running" -> State.RUNNING;
            default -> State.STARTING;
        };

        String name = text(metadata, "name");
        String creationTimestamp = text(metadata, "creationTimestamp");

        return new VirtualMachine(
            name, VirtualMachineNames.stagingPrefix(name),
            creationTimestamp.isEmpty() ? null : Instant.parse(creationTimestamp), failed ? State.ENDED : state,
            String.join(", ", reasons));
    }

    /**
     * @return whether the container failed or can never start
     */
    private static boolean addContainer(List<String> reasons, Map<?, ?> containerStatus) {
        String name = "container " + text(containerStatus, "name") + " ";
        Map<?, ?> state = map(containerStatus, "state");
        Map<?, ?> terminated = map(state, "terminated");

        if (!terminated.isEmpty()) {
            if ("0".equals(text(terminated, "exitCode"))) {
                return false;
            }

            addReason(reasons, name, text(terminated, REASON), text(terminated, MESSAGE));

            return true;
        }

        Map<?, ?> waiting = map(state, "waiting");
        String waitingReason = text(waiting, REASON);

        addReason(reasons, name, waitingReason, text(waiting, MESSAGE));

        return FATAL_WAITING_REASONS.contains(waitingReason);
    }

    private static void addReason(List<String> reasons, String prefix, String reason, String message) {
        if (!reason.isEmpty() || !message.isBlank()) {
            reasons.add(prefix + reason + (message.isBlank() ? "" : ": " + message.trim()));
        }
    }

    private static Map<?, ?> map(Map<?, ?> map, String name) {
        return map.get(name) instanceof Map<?, ?> value ? value : Map.of();
    }
}

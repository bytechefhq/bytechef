/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import com.bytechef.ee.platform.component.runner.vm.ContainerScript;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The pod of a run. An init container brings the input, the main container runs the code, and a third one waits for it
 * and uploads what it left.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class HuaweiCciPodFactory {

    static final String FINISH_CONTAINER = "bytechef-output";
    static final String KEY_LABEL = "bytechef-key";
    static final String MAIN_CONTAINER = "main";
    static final String PREPARE_CONTAINER = "bytechef-init";

    private static final BigDecimal MEBIBYTES_PER_GIBIBYTE = BigDecimal.valueOf(1024);
    private static final BigDecimal MILLI_CPUS_PER_CPU = BigDecimal.valueOf(1000);
    private static final String SCRIPT = ContainerScript.STAGE_DIRECTORY + "/run.sh";
    private static final String STAGE_VOLUME = "stage";
    private static final String WORK_VOLUME = "work";

    private HuaweiCciPodFactory() {
    }

    static Map<String, Object> create(VirtualMachineRequest request, HuaweiCciRunnerSettings runnerSettings) {
        String prepareCommand =
            "curl --fail --silent --show-error --location --retry 5 --output %s '%s' && exec sh %s %s".formatted(
                SCRIPT, request.scriptUrl(), SCRIPT, ContainerScript.PREPARE_STEP);

        Map<String, Object> main = container(
            MAIN_CONTAINER, runnerSettings.image(), List.of("sh", SCRIPT, ContainerScript.RUN_STEP),
            runnerSettings.cpu(), runnerSettings.memory());
        Map<String, Object> finish = sidecar(
            FINISH_CONTAINER, runnerSettings, List.of("sh", SCRIPT, ContainerScript.FINISH_STEP));
        Map<String, Object> prepare = sidecar(
            PREPARE_CONTAINER, runnerSettings, List.of("sh", "-c", prepareCommand));

        Map<String, Object> spec = new HashMap<>();

        spec.put("activeDeadlineSeconds", request.maxLifetime()
            .toSeconds());
        spec.put("containers", List.of(main, finish));
        spec.put("dnsPolicy", "Default");
        spec.put("initContainers", List.of(prepare));
        spec.put("restartPolicy", "Never");
        spec.put("volumes", List.of(volume(STAGE_VOLUME), volume(WORK_VOLUME)));

        String imagePullSecret = runnerSettings.imagePullSecret();

        if (imagePullSecret != null) {
            spec.put("imagePullSecrets", List.of(Map.of("name", imagePullSecret)));
        }

        Map<String, Object> labels = Map.of(
            "app.kubernetes.io/managed-by", VirtualMachineNames.MANAGED_BY, KEY_LABEL,
            VirtualMachineNames.keyHash(request.key()));

        Map<String, Object> metadata = Map.of(
            "annotations", Map.of("resource.cci.io/pod-size-specs", runnerSettings.podSize()), "labels", labels,
            "name", request.name(), "namespace", runnerSettings.namespace());

        return Map.of("apiVersion", "cci/v2", "kind", "Pod", "metadata", metadata, "spec", spec);
    }

    private static Map<String, Object> container(
        String name, String image, List<String> command, BigDecimal cpu, BigDecimal memory) {

        Map<String, String> size = Map.of(
            "cpu", scale(cpu, MILLI_CPUS_PER_CPU) + "m", "memory", scale(memory, MEBIBYTES_PER_GIBIBYTE) + "Mi");

        return Map.of(
            "command", command, "image", image, "name", name, "resources", Map.of("limits", size, "requests", size),
            "terminationMessagePath", "/dev/termination-log", "terminationMessagePolicy", "FallbackToLogsOnError",
            "volumeMounts",
            List.of(
                Map.of("mountPath", ContainerScript.STAGE_DIRECTORY, "name", STAGE_VOLUME),
                Map.of("mountPath", ContainerScript.WORK_DIRECTORY, "name", WORK_VOLUME)));
    }

    private static String scale(BigDecimal value, BigDecimal factor) {
        return value.multiply(factor)
            .setScale(0, RoundingMode.CEILING)
            .toPlainString();
    }

    private static Map<String, Object> sidecar(
        String name, HuaweiCciRunnerSettings runnerSettings, List<String> command) {

        return container(
            name, runnerSettings.fileSidecarImage(), command, HuaweiCciRunnerSettings.SIDECAR_CPU,
            HuaweiCciRunnerSettings.SIDECAR_MEMORY);
    }

    private static Map<String, Object> volume(String name) {
        return Map.of("emptyDir", Map.of(), "name", name);
    }
}

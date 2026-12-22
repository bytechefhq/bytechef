/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.ENTRYPOINT;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.IMAGE;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import com.bytechef.platform.component.runner.remote.DefaultImages;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * @param cpu    the vCPU of the container the code runs in
 * @param memory its memory, in GiB
 * @author Ivica Cardic
 * @version ee
 */
record HuaweiCciRunnerSettings(
    String namespace, String image, BigDecimal cpu, BigDecimal memory, @Nullable String imagePullSecret,
    String fileSidecarImage) {

    static final String BUCKET = "bucket";
    static final String CPU = "cpu";
    static final String FILE_SIDECAR_IMAGE = "fileSidecarImage";
    static final String IMAGE_PULL_SECRET = "imagePullSecret";
    static final String MEMORY = "memory";
    static final String NAMESPACE = "namespace";

    static final BigDecimal SIDECAR_CPU = new BigDecimal("0.25");
    static final BigDecimal SIDECAR_MEMORY = new BigDecimal("0.5");

    private static final Pattern BUCKET_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$");
    /** Runs as root, which CCI cannot ask of another image, so it can read whatever the code leaves. */
    private static final String DEFAULT_FILE_SIDECAR_IMAGE = "buildpack-deps:bookworm-curl";
    private static final int MAX_MEMORY_PER_CPU = 8;
    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9]([a-z0-9.-]{0,251}[a-z0-9])?$");
    private static final List<BigDecimal> POD_CPUS =
        Stream.of("0.25", "0.5", "1", "2", "4", "8", "16", "32", "48", "64")
            .map(BigDecimal::new)
            .toList();
    private static final String TYPE = HuaweiCciTaskRunnerBackend.TYPE;

    static HuaweiCciRunnerSettings of(String languageId, Parameters parameters) {
        String image = VirtualMachineParameters.text(parameters, IMAGE);

        if (image == null) {
            image = DefaultImages.find(languageId)
                .orElseThrow(() -> new IllegalArgumentException(
                    "The %s runner has no default image for language '%s'; name one on the task runner".formatted(
                        TYPE, languageId)));
        }

        String imagePullSecret = VirtualMachineParameters.text(parameters, IMAGE_PULL_SECRET);

        if (imagePullSecret != null) {
            check(NAME_PATTERN, imagePullSecret, "the name of a secret in the namespace");
        }

        String fileSidecarImage = VirtualMachineParameters.text(parameters, FILE_SIDECAR_IMAGE);

        HuaweiCciRunnerSettings runnerSettings = new HuaweiCciRunnerSettings(
            namespace(parameters), image, size(parameters, CPU, "0.5"), size(parameters, MEMORY, "1"),
            imagePullSecret, fileSidecarImage == null ? DEFAULT_FILE_SIDECAR_IMAGE : fileSidecarImage);

        runnerSettings.podSize();

        return runnerSettings;
    }

    static String bucket(Parameters parameters) {
        String bucket = VirtualMachineParameters.requiredText(TYPE, parameters, BUCKET, "a staging bucket");

        check(BUCKET_PATTERN, bucket, "the name of an OBS bucket");

        return bucket;
    }

    static String namespace(Parameters parameters) {
        String namespace = VirtualMachineParameters.requiredText(TYPE, parameters, NAMESPACE, "a CCI namespace");

        check(NAME_PATTERN, namespace, "the name of a CCI namespace");

        return namespace;
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            string(NAMESPACE)
                .label("Namespace")
                .description("The existing CCI 2.0 namespace the pod runs in. It has to be bound to a network.")
                .required(true),
            string(IMAGE)
                .label("Image")
                .description(
                    "The container image the code runs in. It must contain a shell and the interpreter for the " +
                        "action's language. Defaults to an image for the language.")
                .required(false),
            array(ENTRYPOINT)
                .label("Entrypoint")
                .description(
                    "Replaces the interpreter as a list of arguments, such as python3 and -u. The script or " +
                        "commands file is appended as the last argument either way. Defaults to the interpreter " +
                        "for the action's language. The image must provide sh.")
                .items(string())
                .required(false),
            string(BUCKET)
                .label("Staging Bucket")
                .description(
                    "The OBS bucket in the connection's region that inputs and outputs are staged in, under " +
                        "bytechef/. The pod reaches it only through signed URLs.")
                .required(true),
            number(CPU)
                .label("vCPU")
                .description(
                    "The vCPU of the code's container. The file sidecar takes another 0.25, and CCI bills the next " +
                        "pod size up: 0.5, 1, 2, 4, 8, 16, 32, 48 or 64 vCPU. Defaults to 0.5.")
                .defaultValue(0.5)
                .required(false),
            number(MEMORY)
                .label("Memory (GiB)")
                .description(
                    "The memory of the code's container. The file sidecar takes another 0.5 GiB. A pod can have at " +
                        "most 8 GiB for each vCPU. Defaults to 1.")
                .defaultValue(1.0)
                .required(false),
            string(IMAGE_PULL_SECRET)
                .label("Image Pull Secret")
                .description(
                    "The name of an existing secret in the namespace that holds the login for a private registry. " +
                        "It is used for both images.")
                .required(false),
            string(FILE_SIDECAR_IMAGE)
                .label("File Sidecar Image")
                .description(
                    "The image that moves files in and out of the pod. It has to run as root and needs sh, curl and " +
                        "tar. Change it when the region can only pull from a registry of your own.")
                .defaultValue(DEFAULT_FILE_SIDECAR_IMAGE)
                .required(false),
            VirtualMachineParameters.completionCheckIntervalProperty());
    }

    /**
     * The pod size both containers fit in, as CCI's annotation has it: vCPU and GiB.
     */
    String podSize() {
        BigDecimal podCpu = POD_CPUS.stream()
            .filter(candidate -> candidate.compareTo(cpu.add(SIDECAR_CPU)) >= 0)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "The %s runner's cpu %s is too high: a pod has 64 vCPU at most, and the file sidecar takes 0.25"
                    .formatted(TYPE, cpu.toPlainString())));

        BigDecimal podMemory = memory.add(SIDECAR_MEMORY)
            .setScale(0, RoundingMode.CEILING)
            .max(podCpu);

        if (podMemory.compareTo(podCpu.multiply(BigDecimal.valueOf(MAX_MEMORY_PER_CPU))) > 0) {
            throw new IllegalArgumentException(
                "The %s runner's memory %s GiB is too high for %s vCPU: a pod has 8 GiB for each vCPU at most"
                    .formatted(TYPE, memory.toPlainString(), cpu.toPlainString()));
        }

        return String.format(Locale.ROOT, "%.2f_%.1f", podCpu, podMemory);
    }

    private static void check(Pattern pattern, String value, String expected) {
        if (!pattern.matcher(value)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner expects %s, not '%s'".formatted(TYPE, expected, value));
        }
    }

    private static BigDecimal size(Parameters parameters, String name, String defaultValue) {
        String value = VirtualMachineParameters.text(parameters, name);

        BigDecimal size;

        try {
            size = new BigDecimal(value == null ? defaultValue : value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                "The %s runner's %s '%s' is not a number".formatted(TYPE, name, value), exception);
        }

        if (size.compareTo(SIDECAR_CPU) < 0) {
            throw new IllegalArgumentException("The %s runner's %s must be at least 0.25".formatted(TYPE, name));
        }

        return size;
    }
}

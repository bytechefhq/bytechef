/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * What a MicroVM image is built from: the task's container image, and the agent that answers Lambda's hooks.
 *
 * @author Ivica Cardic
 * @version ee
 */
record MicrovmImageArtifact(String dockerfile, String agent) {

    static final String AGENT = "/bytechef/agent";
    static final int HOOK_PORT = 9000;

    private static final String AGENT_FILE = "agent.go";
    private static final String GO_IMAGE = "public.ecr.aws/docker/library/golang:1.25-alpine";
    private static final int NAME_HASH_LENGTH = 32;

    static MicrovmImageArtifact of(String image) {
        String dockerfile = String.join(
            "\n",
            "FROM " + GO_IMAGE + " AS bytechef-agent",
            "COPY " + AGENT_FILE + " /src/" + AGENT_FILE,
            "RUN CGO_ENABLED=0 go build -o /agent /src/" + AGENT_FILE,
            "FROM " + image,
            "USER 0",
            "COPY --from=bytechef-agent /agent " + AGENT,
            "COPY --from=bytechef-agent /etc/ssl/certs/ca-certificates.crt /bytechef/ca-certificates.crt",
            "ENTRYPOINT [\"" + AGENT + "\", \"serve\"]",
            "CMD []",
            "");

        return new MicrovmImageArtifact(dockerfile, readAgent());
    }

    /**
     * A name for the MicroVM image that changes with everything the image is built from.
     */
    String imageName(AwsLambdaMicrovmRunnerSettings runnerSettings) {
        String text = String.join(
            "\n", dockerfile, agent, runnerSettings.architecture(), String.valueOf(runnerSettings.memory()),
            runnerSettings.buildRoleArn());

        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            return "bytechef-" + HexFormat.of()
                .formatHex(messageDigest.digest(text.getBytes(StandardCharsets.UTF_8)))
                .substring(0, NAME_HASH_LENGTH);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    byte[] zip() {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            writeEntry(zipOutputStream, "Dockerfile", dockerfile);
            writeEntry(zipOutputStream, AGENT_FILE, agent);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        return byteArrayOutputStream.toByteArray();
    }

    private static String readAgent() {
        try (InputStream inputStream = MicrovmImageArtifact.class.getResourceAsStream("/microvm/" + AGENT_FILE)) {
            if (inputStream == null) {
                throw new IllegalStateException("The MicroVM agent is missing from the classpath");
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void writeEntry(ZipOutputStream zipOutputStream, String name, String content) throws IOException {
        zipOutputStream.putNextEntry(new ZipEntry(name));
        zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
        zipOutputStream.closeEntry();
    }
}

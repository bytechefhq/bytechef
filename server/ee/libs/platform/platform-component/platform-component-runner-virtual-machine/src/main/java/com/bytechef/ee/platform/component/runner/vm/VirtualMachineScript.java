/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The shell scripts a machine runs. The first one is small and holds only the address of the second, because a cloud
 * shows a machine's startup script to everyone who may read the machine, while the second one holds the task's
 * environment variables.
 *
 * <p>
 * The machine reports by uploading objects, so it needs no credentials and no agent: {@code started} before the code
 * runs, then the output archive, then {@code exit} with the code's exit code, or with {@code failed:} and a reason when
 * the code could not run.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class VirtualMachineScript {

    public static final String FAILED_PREFIX = "failed:";
    /** Under /var/lib, which images with a read-only system disk keep writable. */
    static final String ROOT_DIRECTORY = "/var/lib/bytechef";
    static final String WORK_DIRECTORY = ROOT_DIRECTORY + "/work";

    private static final String TRANSFER_ATTEMPTS = "1 2 3 4 5 6 7 8";

    private VirtualMachineScript() {
    }

    /**
     * What the machine runs when it boots.
     */
    static String startupScript(String scriptUrl, Transfer transfer, Duration maxLifetime, Machine machine) {
        String stageDirectory = machine.stageDirectory();

        List<String> lines = new ArrayList<>();

        lines.add("#!/bin/sh");
        // Some clouds run the script again when the machine restarts, which must not run the task twice.
        if (machine.reused()) {
            String lastRunFile = ROOT_DIRECTORY + "/last-run";

            lines.add("[ \"$(cat " + lastRunFile + " 2>/dev/null)\" = " + machine.name() + " ] && exit 0");
            lines.add("mkdir -p " + ROOT_DIRECTORY + " && echo " + machine.name() + " >" + lastRunFile);
            // A run that was killed could not remove its files. No run lives longer than 7 days.
            lines.add("find " + ROOT_DIRECTORY + " -mindepth 1 -maxdepth 1 -type d -mtime +7 -exec rm -rf {} +");
        } else {
            lines.add("[ -e " + stageDirectory + "/run.sh ] && exit 0");
        }

        if (machine.poweredOff()) {
            lines.add("shutdown -h +" + (maxLifetime.toMinutes() + 1) + " >/dev/null 2>&1");
        }

        lines.add("mkdir -p " + stageDirectory + " && chmod 700 " + stageDirectory);
        lines.add("for attempt in " + TRANSFER_ATTEMPTS + "; do");
        lines.add(
            "  if " + transfer.downloadCommand() + " " + stageDirectory + "/run.sh " + quote(scriptUrl) +
                "; then exec sh " + stageDirectory + "/run.sh; fi");
        lines.add("  sleep 3");
        lines.add("done");
        lines.add("echo 'ByteChef: the task could not be downloaded from the staging bucket' >&2");
        lines.add(machine.poweredOff() ? "shutdown -h now || poweroff" : "exit 1");

        return text(lines);
    }

    /**
     * What the machine runs next: it downloads the input, runs the code and uploads what the code left.
     */
    static String runScript(RemoteJobSpec spec, Urls urls, Transfer transfer, Duration maxLifetime, Machine machine) {
        String workDirectory = quote(spec.remoteWorkingDirectory());

        List<String> lines = new ArrayList<>();

        lines.add("#!/bin/sh");
        lines.add("stage=" + quote(machine.stageDirectory()));
        lines.add("work=" + workDirectory);

        if (machine.reused()) {
            lines.add("trap 'cd /; rm -rf \"$work\" \"$stage\"; exit 1' HUP INT TERM");
        }

        lines.addAll(putFunction(transfer));
        lines.add("finish() {");
        lines.add("  printf '%s\\n' \"$1\" >\"$stage/exit\"");
        lines.add("  put \"$stage/exit\" " + quote(urls.exit()) + " || cat \"$stage/error\" >&2");

        if (machine.poweredOff()) {
            lines.add("  shutdown -h now || poweroff");
        }

        if (machine.reused()) {
            lines.add("  cd / && rm -rf \"$work\" \"$stage\"");
        }

        lines.add("  exit 0");
        lines.add("}");
        lines.add("fail() { finish \"" + FAILED_PREFIX + " $1: $(tail -c 500 \"$stage/error\")\"; }");
        lines.add("rm -rf \"$work\"");
        lines.add("mkdir -p \"$work\" 2>\"$stage/error\" || fail 'the working directory could not be created'");
        lines.add("echo started >\"$stage/started\"");
        lines.add(
            "put \"$stage/started\" " + quote(urls.started()) + " || fail 'the staging bucket could not be written'");
        lines.add(
            transfer.downloadCommand() + " \"$stage/input.tar\" " + quote(urls.input()) +
                " 2>\"$stage/error\" || fail 'the input could not be downloaded'");
        lines.addAll(unpackCommands());
        // Nobody deletes a reused machine, so the code there needs an end of its own.
        lines.add(
            (machine.reused() ? "timeout -k 10 " + maxLifetime.toSeconds() + " " : "") + runCommand(spec));
        lines.add("code=$?");
        lines.add("cd \"$work\" 2>\"$stage/error\" || fail 'the code deleted its working directory'");
        lines.addAll(packCommands());
        lines.add(
            "put \"$stage/output.tar\" " + quote(urls.output()) + " || fail 'the output could not be uploaded'");
        lines.add("finish \"$code\"");

        return text(lines);
    }

    /**
     * The commands that unpack the input into the working directory. They call the script's {@code fail} function.
     */
    static List<String> unpackCommands() {
        List<String> lines = new ArrayList<>();

        lines.add("cd \"$work\"");
        lines.add("tar -xf \"$stage/input.tar\" 2>\"$stage/error\" || fail 'the input could not be unpacked'");
        lines.add("rm -f \"$stage/input.tar\"");
        lines.add("mkdir -p " + RemoteJobSpec.OUTPUT_DIRECTORY_NAME);

        return lines;
    }

    /**
     * The command that runs the code and leaves what it prints in the stage directory.
     */
    static String runCommand(RemoteJobSpec spec) {
        String environment = spec.environment()
            .entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> quote(entry.getKey() + "=" + entry.getValue()))
            .collect(Collectors.joining(" "));

        List<String> command = new ArrayList<>(spec.interpreter());

        command.add(spec.remoteSourcePath());

        return "env " + environment + " " + command.stream()
            .map(VirtualMachineScript::quote)
            .collect(Collectors.joining(" ")) + " </dev/null >\"$stage/stdout\" 2>\"$stage/stderr\"";
    }

    /**
     * The commands that pack what the code left. They call the script's {@code fail} function.
     */
    static List<String> packCommands() {
        List<String> lines = new ArrayList<>();

        lines.add("rm -rf " + RemoteJobSpec.STDOUT_FILE_NAME + " " + RemoteJobSpec.STDERR_FILE_NAME);
        lines.add("mv \"$stage/stdout\" " + RemoteJobSpec.STDOUT_FILE_NAME);
        lines.add("mv \"$stage/stderr\" " + RemoteJobSpec.STDERR_FILE_NAME);
        lines.add("mkdir -p " + RemoteJobSpec.OUTPUT_DIRECTORY_NAME);
        lines.add(
            "tar -cf \"$stage/output.tar\" " + RemoteJobSpec.OUTPUT_DIRECTORY_NAME + " " +
                RemoteJobSpec.STDOUT_FILE_NAME + " " + RemoteJobSpec.STDERR_FILE_NAME +
                " 2>\"$stage/error\" || fail 'the output could not be packed'");

        return lines;
    }

    /**
     * A function that uploads a file, and leaves what went wrong in the stage directory.
     */
    static List<String> putFunction(Transfer transfer) {
        List<String> lines = new ArrayList<>();

        lines.add("put() {");
        lines.add("  for attempt in " + TRANSFER_ATTEMPTS + "; do");
        lines.add("    " + transfer.uploadCommand() + " \"$1\" \"$2\" 2>\"$stage/error\" && return 0");
        lines.add("    sleep 3");
        lines.add("  done");
        lines.add("  return 1");
        lines.add("}");

        return lines;
    }

    static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    static String text(List<String> lines) {
        return String.join("\n", lines) + "\n";
    }

    /**
     * How the machine moves files. The path of a local file and an address are appended to each command, in this order.
     */
    public record Transfer(String downloadCommand, String uploadCommand) {

        private static final String CURL =
            "curl --fail --silent --show-error --location --connect-timeout 20 --retry 3";

        /**
         * @param uploadHeaders the headers a request to a signed upload address has to send
         */
        public static Transfer curl(Map<String, String> uploadHeaders) {
            String headers = uploadHeaders.entrySet()
                .stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> " --header " + quote(entry.getKey() + ": " + entry.getValue()))
                .collect(Collectors.joining());

            return new Transfer(CURL + " --output", CURL + headers + " --upload-file");
        }
    }

    /**
     * @param name       the name of the run
     * @param reused     whether the machine existed before the run and stays afterwards
     * @param poweredOff whether the machine switches itself off when it is done, and after its longest lifetime
     */
    record Machine(String name, boolean reused, boolean poweredOff) {

        String stageDirectory() {
            return ROOT_DIRECTORY + "/" + (reused ? name : "stage");
        }
    }

    record Urls(String input, String started, String output, String exit) {
    }
}

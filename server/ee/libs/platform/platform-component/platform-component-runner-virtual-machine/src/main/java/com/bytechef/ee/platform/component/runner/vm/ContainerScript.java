/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import java.util.ArrayList;
import java.util.List;

/**
 * The script of a machine that is a group of containers which share two directories. The image the code runs in then
 * needs a shell only; an image with curl and tar moves the files.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class ContainerScript {

    public static final String STAGE_DIRECTORY = "/bytechef/stage";
    public static final String WORK_DIRECTORY = "/bytechef/work";

    /** Downloads the input, before the two other steps. */
    public static final String PREPARE_STEP = "prepare";
    /** Runs the code. Its own exit code is 0 unless the container was killed. */
    public static final String RUN_STEP = "run";
    /** Waits for the code to end and uploads what it left. */
    public static final String FINISH_STEP = "finish";

    private ContainerScript() {
    }

    static String script(RemoteJobSpec spec, VirtualMachineScript.Urls urls, VirtualMachineScript.Transfer transfer) {
        List<String> lines = new ArrayList<>();

        lines.add("#!/bin/sh");
        lines.add("stage=" + STAGE_DIRECTORY);
        lines.add("work=" + WORK_DIRECTORY);
        lines.addAll(VirtualMachineScript.putFunction(transfer));
        lines.add("report() {");
        lines.add("  printf '%s\\n' \"$1\" >\"$stage/exit\"");
        lines.add("  put \"$stage/exit\" " + VirtualMachineScript.quote(urls.exit()));
        lines.add("}");
        lines.add("fail() {");
        lines.add("  reason=\"$1: $(tail -c 500 \"$stage/error\")\"");
        // Kubernetes shows this file as the container's message.
        lines.add("  printf '%s\\n' \"$reason\" >/dev/termination-log 2>/dev/null");
        lines.add("  report \"" + VirtualMachineScript.FAILED_PREFIX + " $reason\"");
        lines.add("  exit 1");
        lines.add("}");
        lines.add("case \"$1\" in");
        lines.add(PREPARE_STEP + ")");
        lines.add("echo started >\"$stage/started\"");
        lines.add(
            "put \"$stage/started\" " + VirtualMachineScript.quote(urls.started()) +
                " || fail 'the staging bucket could not be written'");
        lines.add(
            transfer.downloadCommand() + " \"$stage/input.tar\" " + VirtualMachineScript.quote(urls.input()) +
                " 2>\"$stage/error\" || fail 'the input could not be downloaded'");
        lines.addAll(VirtualMachineScript.unpackCommands());
        // The code may run as another user.
        lines.add("chmod 0777 \"$work\" \"$work/" + RemoteJobSpec.OUTPUT_DIRECTORY_NAME + "\" \"$stage\"");
        lines.add(";;");
        lines.add(RUN_STEP + ")");
        lines.add("cd \"$work\"");
        lines.add(VirtualMachineScript.runCommand(spec));
        lines.add("echo $? >\"$stage/code.new\"");
        lines.add("mv \"$stage/code.new\" \"$stage/code\"");
        lines.add(";;");
        lines.add(FINISH_STEP + ")");
        lines.add("while [ ! -e \"$stage/code\" ]; do sleep 1; done");
        lines.add("cd \"$work\"");
        lines.addAll(VirtualMachineScript.packCommands());
        lines.add(
            "put \"$stage/output.tar\" " + VirtualMachineScript.quote(urls.output()) +
                " || fail 'the output could not be uploaded'");
        lines.add("report \"$(cat \"$stage/code\")\" || fail 'the result could not be uploaded'");
        lines.add(";;");
        lines.add("esac");

        return VirtualMachineScript.text(lines);
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.runner.TaskRunnerConstants;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteCallRetry;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.bytechef.platform.component.runner.remote.RemoteTaskRunnerBackend;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs a task directly on the operating system of a machine that exists only for that task.
 *
 * <p>
 * The machine downloads its input and uploads its result through signed addresses, so it needs no access to the cloud
 * account and nothing listens on it. Its progress is read from the staging bucket and not from the machine.
 *
 * @author Ivica Cardic
 * @version ee
 */
public abstract class AbstractVirtualMachineTaskRunnerBackend implements RemoteTaskRunnerBackend {

    protected static final String PREFIX_ATTRIBUTE = "prefix";

    private static final Logger log = LoggerFactory.getLogger(AbstractVirtualMachineTaskRunnerBackend.class);

    private static final int MAX_CAUSE_DEPTH = 16;
    private static final int MAX_CONSOLE_LENGTH = 8192;
    private static final int MAX_EXIT_LENGTH = 2048;
    /** What Amazon S3 and Google Cloud Storage accept for a signed address. */
    private static final Duration MAX_URL_VALIDITY = Duration.ofDays(7);
    private static final Duration LIFETIME_MARGIN = Duration.ofMinutes(10);

    private final Duration minimumPollInterval;

    protected AbstractVirtualMachineTaskRunnerBackend(Duration minimumPollInterval) {
        this.minimumPollInterval = minimumPollInterval;
    }

    /**
     * What the cloud's client said about a failed call, in a few words.
     */
    protected abstract String describe(Exception exception);

    /**
     * What an image needs to start the code, for an error message.
     */
    protected abstract String getImageRequirements();

    protected abstract VirtualMachineOperations operations(RemoteJobContext context);

    /**
     * The operations that start a machine, for a cloud where what the task is decides which machine it gets.
     */
    protected VirtualMachineOperations operations(RemoteJobSpec spec, RemoteJobContext context) {
        return operations(context);
    }

    /**
     * Whether the cloud's client uses this exception, or a cause of one, for an interrupt.
     */
    protected boolean isClientInterrupt(Throwable exception) {
        return false;
    }

    /**
     * Whether a call that failed may succeed later, because the cloud is busy or did not answer.
     */
    protected boolean isTransient(Exception exception) {
        return exception instanceof IOException;
    }

    @Override
    public String getRemoteWorkingDirectory() {
        return VirtualMachineScript.WORK_DIRECTORY;
    }

    @Override
    public String getRemoteWorkingDirectory(RemoteJobKey key, Parameters runnerParameters) {
        return isMachineReused(runnerParameters)
            ? VirtualMachineScript.ROOT_DIRECTORY + "/" + VirtualMachineNames.keyHash(key)
            : getRemoteWorkingDirectory();
    }

    @Override
    public boolean isContainerized() {
        return false;
    }

    @Override
    public Optional<RemoteJobHandle> find(RemoteJobKey key, RemoteJobContext context) {
        try (VirtualMachineOperations operations = operations(context)) {
            List<VirtualMachine> virtualMachines = operations.findMachines(key)
                .stream()
                .filter(virtualMachine -> virtualMachine.prefix() != null)
                .sorted(
                    Comparator
                        .comparing(
                            VirtualMachine::createdAt, Comparator.nullsFirst(Comparator.<Instant>naturalOrder()))
                        .reversed())
                .toList();

            for (VirtualMachine virtualMachine : virtualMachines) {
                // A machine that was kept after its task has no staged objects any more.
                String objectName = virtualMachine.state() == VirtualMachine.State.ENDED
                    ? VirtualMachineNames.EXIT_OBJECT : VirtualMachineNames.SCRIPT_OBJECT;

                if (operations.objectExists(virtualMachine.prefix() + objectName)) {

                    return Optional.of(handle(virtualMachine.id(), virtualMachine.prefix()));
                }
            }

            return Optional.empty();
        } catch (IOException | RuntimeException exception) {
            if (isInterrupt(exception)) {
                Thread.currentThread()
                    .interrupt();

                throw new IllegalStateException(
                    "Interrupted while the %s runner was looking for a machine to resume".formatted(getType()),
                    exception);
            }

            throw clientFailure("looking for a machine to resume", exception);
        }
    }

    @Override
    public RemoteJobHandle submit(
        RemoteJobSpec spec, InputStream inputArchive, Deadline runningDeadline, RemoteJobContext context)
        throws InterruptedException {

        String name = VirtualMachineNames.newName(spec.key());

        String prefix = VirtualMachineNames.stagingPrefix(name);
        Duration maxLifetime = context.completionBudget()
            .plus(LIFETIME_MARGIN);

        VirtualMachineScript.Machine machine = machine(name, spec.runnerParameters());

        boolean submitted = false;

        try (VirtualMachineOperations operations = operations(spec, context)) {
            try {
                stage(
                    operations, prefix + VirtualMachineNames.INPUT_OBJECT,
                    path -> Files.copy(inputArchive, path, StandardCopyOption.REPLACE_EXISTING));

                VirtualMachineScript.Urls urls = new VirtualMachineScript.Urls(
                    operations.signGetUrl(prefix + VirtualMachineNames.INPUT_OBJECT, maxLifetime),
                    operations.signPutUrl(prefix + VirtualMachineNames.STARTED_OBJECT, maxLifetime),
                    operations.signPutUrl(prefix + VirtualMachineNames.OUTPUT_OBJECT, maxLifetime),
                    operations.signPutUrl(prefix + VirtualMachineNames.EXIT_OBJECT, maxLifetime));

                String script = isContainerGroup()
                    ? ContainerScript.script(spec, urls, operations.transfer())
                    : VirtualMachineScript.runScript(spec, urls, operations.transfer(), maxLifetime, machine);

                stage(
                    operations, prefix + VirtualMachineNames.SCRIPT_OBJECT, path -> Files.writeString(path, script));

                String scriptUrl = operations.signGetUrl(prefix + VirtualMachineNames.SCRIPT_OBJECT, maxLifetime);

                String startupScript = VirtualMachineScript.startupScript(
                    scriptUrl, operations.transfer(), maxLifetime, machine);

                String id = operations.createMachine(
                    new VirtualMachineRequest(name, prefix, spec.key(), scriptUrl, startupScript, maxLifetime),
                    runningDeadline);

                submitted = true;

                return handle(id, prefix);
            } finally {
                if (!submitted) {
                    uninterrupted(() -> deleteStagedObjects(operations, prefix));
                }
            }
        } catch (IOException | RuntimeException exception) {
            throw failure("starting the machine", exception);
        }
    }

    @Override
    public RemoteJobExit await(
        RemoteJobHandle handle, Deadline runningDeadline, Deadline completionDeadline, RemoteLogSink logSink,
        RemoteJobContext context) throws InterruptedException {

        Duration pollInterval = pollInterval(context.runnerParameters());
        String prefix = prefix(handle);
        IllegalStateException notStarted;

        RemoteCallRetry remoteCallRetry = new RemoteCallRetry(
            pollInterval, completionDeadline, exception -> !isInterrupt(exception) && isTransient(exception));

        try (VirtualMachineOperations operations = operations(context)) {
            boolean seen = false;
            boolean started = false;

            while (true) {
                RemoteJobExit exit = remoteCallRetry.call(() -> readExit(operations, prefix));

                if (exit != null) {
                    return exit;
                }

                VirtualMachine virtualMachine = remoteCallRetry.call(() -> operations.getMachine(handle.id()));

                seen = seen || virtualMachine != null;

                // A cloud may take a moment to show a machine it has just created.
                boolean gone = virtualMachine == null && (seen || runningDeadline.isExpired());

                if (gone || (virtualMachine != null && virtualMachine.state() == VirtualMachine.State.ENDED)) {
                    // The machine may have reported and switched itself off between the two reads.
                    exit = remoteCallRetry.call(() -> readExit(operations, prefix));

                    if (exit != null) {
                        return exit;
                    }

                    appendConsole(operations, handle.id(), logSink);

                    return new RemoteJobExit(
                        true, null, virtualMachine == null
                            ? "the machine %s disappeared".formatted(handle.id())
                            : "the machine %s ended before it reported a result: %s".formatted(
                                handle.id(), virtualMachine.reason()));
                }

                if (completionDeadline.isExpired()) {
                    return RemoteJobExit.timedOut();
                }

                started = started || Boolean.TRUE.equals(
                    remoteCallRetry.call(
                        () -> operations.objectExists(prefix + VirtualMachineNames.STARTED_OBJECT)));

                if (!started && runningDeadline.isExpired()) {
                    appendConsole(operations, handle.id(), logSink);

                    notStarted = new IllegalStateException(
                        "The %s machine %s did not start the code within %s (%s). %s".formatted(
                            getType(), handle.id(), runningDeadline.getBudget(),
                            virtualMachine == null ? "not visible yet" : virtualMachine.reason(),
                            getImageRequirements()));

                    break;
                }

                Thread.sleep(pollInterval.toMillis());
            }
        } catch (IOException | RuntimeException exception) {
            throw failure("waiting for the machine", exception);
        }

        throw notStarted;
    }

    @Override
    public @Nullable InputStream collect(RemoteJobHandle handle, Deadline completionDeadline, RemoteJobContext context)
        throws InterruptedException {

        VirtualMachineOperations operations = operations(context);

        boolean handedOver = false;

        try {
            InputStream inputStream = operations.getObject(prefix(handle) + VirtualMachineNames.OUTPUT_OBJECT);

            if (inputStream == null) {
                return null;
            }

            InputStream closingInputStream = new FilterInputStream(inputStream) {

                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        operations.close();
                    }
                }
            };

            handedOver = true;

            return closingInputStream;
        } catch (IOException | RuntimeException exception) {
            throw failure("collecting the outputs", exception);
        } finally {
            if (!handedOver) {
                operations.close();
            }
        }
    }

    @Override
    public void cleanup(RemoteJobHandle handle, CleanupMode cleanupMode, RemoteJobContext context) {
        if (cleanupMode == CleanupMode.DETACH) {
            detach(handle, context);

            return;
        }

        uninterrupted(() -> {
            try (VirtualMachineOperations operations = operations(context)) {
                cleanupMachine(operations, handle.id(), cleanupMode, context.runnerParameters());

                deleteStagedObjects(operations, prefix(handle));
            }
        });
    }

    protected ComponentConnection connection(RemoteJobContext context) {
        ComponentConnection connection = context.connection();

        if (connection == null) {
            throw new IllegalArgumentException(
                "The %s runner needs a connection; select one in the task's connections".formatted(getTitle()));
        }

        return connection;
    }

    /**
     * Whether the startup script may switch the machine off, which a machine that is a container cannot do.
     */
    protected boolean isPoweredOffByScript() {
        return true;
    }

    /**
     * Whether the machine is a group of containers, which run the steps of {@link ContainerScript}.
     */
    protected boolean isContainerGroup() {
        return false;
    }

    /**
     * Whether the task runs on a machine that existed before it and stays afterwards.
     */
    protected boolean isMachineReused(Parameters runnerParameters) {
        return false;
    }

    /**
     * What happens to a machine the runner created. A runner that offers no choice deletes it.
     */
    protected MachineCleanup machineCleanup(Parameters runnerParameters) {
        return MachineCleanup.DELETE;
    }

    /**
     * What happens to the machine of an ended task whose results stay in the staging storage. A machine that costs
     * nothing then, because it is gone or has switched itself off, needs nothing. A machine of the user's own is given
     * back when the results stay on request; after an interrupt it still leads to the results that are to be resumed.
     */
    protected MachineCleanup detachedMachineCleanup(Parameters runnerParameters) {
        return isMachineReused(runnerParameters) && !runnerParameters.getBoolean(TaskRunnerConstants.DELETE, true)
            ? MachineCleanup.DELETE : MachineCleanup.KEEP;
    }

    protected void validateCommon(RemoteJobContext context) {
        Duration completionBudget = context.completionBudget();

        if (completionBudget.plus(LIFETIME_MARGIN)
            .compareTo(MAX_URL_VALIDITY) > 0) {

            throw new IllegalArgumentException(
                ("The %s runner cannot run a task for %s: the addresses the machine uploads its result to expire " +
                    "after 7 days").formatted(getType(), completionBudget));
        }

        VirtualMachineParameters.completionCheckInterval(getType(), context.runnerParameters());
    }

    protected static Duration maxLifetime(RemoteJobContext context) {
        return context.completionBudget()
            .plus(LIFETIME_MARGIN);
    }

    private void appendConsole(VirtualMachineOperations operations, String id, RemoteLogSink logSink) {
        quietly("read the console of the machine " + id, () -> {
            String console = operations.readConsole(id);

            if (console.isBlank()) {
                return;
            }

            String tail = console.length() > MAX_CONSOLE_LENGTH
                ? console.substring(console.length() - MAX_CONSOLE_LENGTH) : console;

            byte[] bytes = ("The machine's console:\n" + tail.stripTrailing() + "\n")
                .getBytes(StandardCharsets.UTF_8);

            logSink.appendStderr(bytes, bytes.length);
        });
    }

    private void cleanupMachine(
        VirtualMachineOperations operations, String id, CleanupMode cleanupMode, Parameters runnerParameters) {

        if (cleanupMode == CleanupMode.KILL_AND_DELETE) {
            quietly("delete the machine " + id, () -> operations.killMachine(id));
        } else {
            cleanupMachine(
                operations, id,
                isMachineReused(runnerParameters) ? MachineCleanup.DELETE : machineCleanup(runnerParameters));
        }
    }

    private void cleanupMachine(VirtualMachineOperations operations, String id, MachineCleanup machineCleanup) {
        switch (machineCleanup) {
            case STOP -> quietly("stop the machine " + id, () -> operations.stopMachine(id));
            case KEEP -> log.info("The {} runner keeps the machine {}", getType(), id);
            default -> quietly("delete the machine " + id, () -> operations.deleteMachine(id));
        }
    }

    /**
     * Leaves a run that goes on alone, so that it can be found again, and gives up the machine of one that has ended.
     */
    private void detach(RemoteJobHandle handle, RemoteJobContext context) {
        MachineCleanup machineCleanup = detachedMachineCleanup(context.runnerParameters());

        if (machineCleanup == MachineCleanup.KEEP) {
            return;
        }

        uninterrupted(() -> {
            try (VirtualMachineOperations operations = operations(context)) {
                quietly("give up the machine " + handle.id(), () -> {
                    if (hasEnded(operations, handle)) {
                        cleanupMachine(operations, handle.id(), machineCleanup);
                    }
                });
            }
        });
    }

    private boolean hasEnded(VirtualMachineOperations operations, RemoteJobHandle handle) throws IOException {
        if (operations.objectExists(prefix(handle) + VirtualMachineNames.EXIT_OBJECT)) {
            return true;
        }

        VirtualMachine virtualMachine = operations.getMachine(handle.id());

        return virtualMachine != null && virtualMachine.state() == VirtualMachine.State.ENDED;
    }

    private VirtualMachineScript.Machine machine(String name, Parameters runnerParameters) {
        boolean reused = isMachineReused(runnerParameters);

        boolean poweredOff = isPoweredOffByScript() && !reused &&
            machineCleanup(runnerParameters) != MachineCleanup.KEEP;

        return new VirtualMachineScript.Machine(name, reused, poweredOff);
    }

    private IllegalStateException clientFailure(String phase, Exception exception) {
        return new IllegalStateException(
            "The %s runner failed while %s: %s".formatted(getType(), phase, describe(exception)), exception);
    }

    private void deleteStagedObjects(VirtualMachineOperations operations, String prefix) {
        List<String> names = List.of(
            VirtualMachineNames.INPUT_OBJECT, VirtualMachineNames.SCRIPT_OBJECT, VirtualMachineNames.STARTED_OBJECT,
            VirtualMachineNames.OUTPUT_OBJECT, VirtualMachineNames.EXIT_OBJECT, VirtualMachineNames.MACHINE_OBJECT);

        for (String name : names) {
            quietly("delete the staged object " + prefix + name, () -> operations.deleteObject(prefix + name));
        }
    }

    private RuntimeException failure(String phase, Exception exception) throws InterruptedException {
        if (isInterrupt(exception)) {
            Thread.interrupted();

            InterruptedException interruptedException = new InterruptedException(
                "Interrupted while the %s runner was %s".formatted(getType(), phase));

            interruptedException.initCause(exception);

            throw interruptedException;
        }

        return clientFailure(phase, exception);
    }

    private Duration pollInterval(Parameters runnerParameters) {
        Duration interval = VirtualMachineParameters.completionCheckInterval(getType(), runnerParameters);

        return interval.compareTo(minimumPollInterval) < 0 ? minimumPollInterval : interval;
    }

    private String prefix(RemoteJobHandle handle) {
        String prefix = handle.attributes()
            .get(PREFIX_ATTRIBUTE);

        if (prefix == null) {
            throw new IllegalStateException("The %s handle %s has no prefix".formatted(getType(), handle.id()));
        }

        return prefix;
    }

    private void quietly(String action, IoRunnable ioRunnable) {
        try {
            ioRunnable.run();
        } catch (IOException | RuntimeException exception) {
            log.warn("The {} runner could not {}", getType(), action, exception);
        }
    }

    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private void stage(VirtualMachineOperations operations, String key, PathWriter pathWriter) throws IOException {
        Path path = Files.createTempFile("bytechef-" + getType() + "-" + UUID.randomUUID() + "-", ".tmp");

        try {
            pathWriter.write(path);

            operations.putObject(key, path);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    private static RemoteJobHandle handle(String id, String prefix) {
        return new RemoteJobHandle(id, Map.of(PREFIX_ATTRIBUTE, prefix));
    }

    private boolean isInterrupt(Throwable exception) {
        if (Thread.currentThread()
            .isInterrupted()) {

            return true;
        }

        Throwable cause = exception;

        for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH; depth++) {
            if (cause instanceof InterruptedException || isClientInterrupt(cause) ||
                (cause instanceof InterruptedIOException && !(cause instanceof SocketTimeoutException))) {

                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }

    /**
     * @return {@code null} while the machine has not reported
     */
    @Nullable
    private static RemoteJobExit readExit(VirtualMachineOperations operations, String prefix) throws IOException {
        String text;

        try (InputStream inputStream = operations.getObject(prefix + VirtualMachineNames.EXIT_OBJECT)) {
            if (inputStream == null) {
                return null;
            }

            text = new String(inputStream.readNBytes(MAX_EXIT_LENGTH), StandardCharsets.UTF_8).trim();
        }

        if (text.startsWith(VirtualMachineScript.FAILED_PREFIX)) {
            return new RemoteJobExit(
                true, null, text.substring(VirtualMachineScript.FAILED_PREFIX.length())
                    .trim());
        }

        try {
            return RemoteJobExit.of(Integer.parseInt(text));
        } catch (NumberFormatException exception) {
            return new RemoteJobExit(true, null, "the machine reported '%s' instead of an exit code".formatted(text));
        }
    }

    /**
     * Runs a cleanup that an interrupt pending on this thread must not cut short.
     */
    private static void uninterrupted(Runnable runnable) {
        boolean interrupted = Thread.interrupted();

        try {
            runnable.run();
        } finally {
            if (interrupted) {
                Thread.currentThread()
                    .interrupt();
            }
        }
    }

    @FunctionalInterface
    private interface IoRunnable {

        void run() throws IOException;
    }

    @FunctionalInterface
    private interface PathWriter {

        void write(Path path) throws IOException;
    }
}

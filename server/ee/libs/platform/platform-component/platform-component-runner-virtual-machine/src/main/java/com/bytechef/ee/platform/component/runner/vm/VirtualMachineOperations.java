/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * What a runner needs from its cloud: machines, and one bucket to stage files in. A read returns {@code null} for what
 * does not exist, and a delete ignores it.
 *
 * @author Ivica Cardic
 * @version ee
 */
public interface VirtualMachineOperations extends AutoCloseable {

    void putObject(String key, Path file) throws IOException;

    @Nullable
    InputStream getObject(String key) throws IOException;

    boolean objectExists(String key) throws IOException;

    void deleteObject(String key) throws IOException;

    String signGetUrl(String key, Duration validity);

    String signPutUrl(String key, Duration validity);

    /**
     * How the machine moves files to and from the signed addresses.
     */
    default VirtualMachineScript.Transfer transfer() {
        return VirtualMachineScript.Transfer.curl(Map.of());
    }

    /**
     * Starts a machine and returns its id. A call that fails leaves nothing behind.
     */
    String createMachine(VirtualMachineRequest request, Deadline deadline) throws IOException, InterruptedException;

    @Nullable
    VirtualMachine getMachine(String id) throws IOException;

    List<VirtualMachine> findMachines(RemoteJobKey key) throws IOException;

    void deleteMachine(String id) throws IOException;

    /**
     * Ends code that still runs, and deletes the machine. A machine the user keeps needs more than
     * {@link #deleteMachine} for that.
     */
    default void killMachine(String id) throws IOException {
        deleteMachine(id);
    }

    /**
     * Switches the machine off for good and leaves it in the account.
     */
    default void stopMachine(String id) throws IOException {
        throw new UnsupportedOperationException("This runner's machines cannot be stopped");
    }

    /**
     * The end of what the machine wrote to its console, or an empty text when the cloud has none.
     */
    String readConsole(String id) throws IOException;

    @Override
    void close();
}

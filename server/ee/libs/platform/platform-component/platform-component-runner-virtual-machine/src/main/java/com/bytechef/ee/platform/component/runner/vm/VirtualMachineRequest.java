/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.time.Duration;

/**
 * @param scriptUrl     the address of the script that does the work, which the startup script downloads
 * @param startupScript a shell script the machine runs once, as root, when it boots
 * @param maxLifetime   how long the machine may exist, for a cloud that can enforce it itself
 * @author Ivica Cardic
 * @version ee
 */
public record VirtualMachineRequest(
    String name, String prefix, RemoteJobKey key, String scriptUrl, String startupScript, Duration maxLifetime) {
}

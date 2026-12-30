/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

/**
 * What happens to a machine the runner created, once its task has ended.
 *
 * @author Ivica Cardic
 * @version ee
 */
public enum MachineCleanup {

    DELETE,

    STOP,

    KEEP
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.role;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface CustomRoleUsageCounter {

    long countByCustomRoleId(long customRoleId);

    String getUsageName();
}

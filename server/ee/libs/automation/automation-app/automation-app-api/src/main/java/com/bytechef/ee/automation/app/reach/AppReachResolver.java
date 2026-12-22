/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.reach;

import com.bytechef.ee.automation.app.domain.AppInstance;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppReachResolver {

    AppReach getReach(AppInstance appInstance);
}

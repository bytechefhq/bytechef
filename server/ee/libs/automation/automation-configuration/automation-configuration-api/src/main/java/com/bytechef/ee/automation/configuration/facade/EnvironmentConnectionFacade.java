/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EnvironmentConnectionFacade {

    long createConnection(
        long workspaceId, Environment environment, String name, String componentName,
        @Nullable Integer connectionVersion, @Nullable AuthorizationType authorizationType,
        Map<String, ?> parameters);

    void deleteConnection(long workspaceId, Environment environment, long connectionId);
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.grpc.exception;

import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ComponentDisabledErrorType extends AbstractErrorType {

    public ComponentDisabledErrorType(int errorKey) {
        super(ClusterElementDefinition.class, errorKey);
    }
}

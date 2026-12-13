/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.exception;

import com.bytechef.exception.AbstractErrorType;
import com.bytechef.platform.configuration.domain.Environment;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EnvironmentResourceErrorType extends AbstractErrorType {

    public static final EnvironmentResourceErrorType PROJECT_NOT_FOUND = new EnvironmentResourceErrorType(100);

    public static final EnvironmentResourceErrorType PROJECT_DEPLOYED_ELSEWHERE =
        new EnvironmentResourceErrorType(101);

    public static final EnvironmentResourceErrorType WORKFLOW_NOT_FOUND = new EnvironmentResourceErrorType(102);

    public static final EnvironmentResourceErrorType WORKFLOW_NOT_DELETABLE = new EnvironmentResourceErrorType(103);

    public static final EnvironmentResourceErrorType WORKFLOW_NOT_RUNNABLE = new EnvironmentResourceErrorType(104);

    public static final EnvironmentResourceErrorType PROJECT_DEPLOYMENT_NOT_FOUND =
        new EnvironmentResourceErrorType(105);

    public static final EnvironmentResourceErrorType PROJECT_VERSION_NOT_PUBLISHED =
        new EnvironmentResourceErrorType(106);

    public static final EnvironmentResourceErrorType CONNECTION_NOT_FOUND = new EnvironmentResourceErrorType(107);

    public static final EnvironmentResourceErrorType INVALID_CONNECTION = new EnvironmentResourceErrorType(108);

    private EnvironmentResourceErrorType(int errorKey) {
        super(Environment.class, errorKey);
    }
}

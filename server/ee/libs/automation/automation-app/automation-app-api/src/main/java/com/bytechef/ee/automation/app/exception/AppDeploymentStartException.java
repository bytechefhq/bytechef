/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.exception;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppDeploymentStartException extends RuntimeException {

    private final Reason reason;

    public AppDeploymentStartException(Reason reason) {
        super(reason.name());

        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    public enum Reason {

        CONNECTION_REFUSED, GIT_REF_MISSING, PROJECT_NOT_FOUND
    }
}

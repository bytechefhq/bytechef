/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.audit;

import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppAuditPublisher {

    void publish(AppAuditEvent eventType, long appId);

    void publish(AppAuditEvent eventType, long appId, Map<String, Object> additionalData);

    void publishAfterCommit(AppAuditEvent eventType, long appId, Map<String, Object> additionalData);
}

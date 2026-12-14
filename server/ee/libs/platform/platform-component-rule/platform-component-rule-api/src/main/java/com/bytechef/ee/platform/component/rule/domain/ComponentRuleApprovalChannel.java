/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.domain;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record ComponentRuleApprovalChannel(
    String componentName, int componentVersion, String clusterElementName, @Nullable Map<String, Object> parameters,
    @Nullable Long connectionId) {

    private static final String CLUSTER_ELEMENT_NAME = "clusterElementName";
    private static final String COMPONENT_NAME = "componentName";
    private static final String COMPONENT_VERSION = "componentVersion";
    private static final String CONNECTION_ID = "connectionId";
    private static final String PARAMETERS = "parameters";

    public ComponentRuleApprovalChannel {
        parameters = parameters == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(parameters));
    }

    @SuppressWarnings("unchecked")
    static ComponentRuleApprovalChannel of(Map<String, ?> map) {
        Object connectionId = map.get(CONNECTION_ID);
        Number componentVersion = (Number) map.get(COMPONENT_VERSION);

        return new ComponentRuleApprovalChannel(
            (String) map.get(COMPONENT_NAME), componentVersion.intValue(), (String) map.get(CLUSTER_ELEMENT_NAME),
            (Map<String, Object>) map.get(PARAMETERS),
            connectionId instanceof Number connectionIdNumber ? connectionIdNumber.longValue() : null);
    }

    Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();

        map.put(CLUSTER_ELEMENT_NAME, clusterElementName);
        map.put(COMPONENT_NAME, componentName);
        map.put(COMPONENT_VERSION, componentVersion);
        map.put(PARAMETERS, parameters);

        if (connectionId != null) {
            map.put(CONNECTION_ID, connectionId);
        }

        return map;
    }
}

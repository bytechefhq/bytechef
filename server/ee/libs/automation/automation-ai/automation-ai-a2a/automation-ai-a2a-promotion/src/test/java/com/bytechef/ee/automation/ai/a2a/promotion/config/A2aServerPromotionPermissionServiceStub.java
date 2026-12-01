/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.a2a.promotion.config;

import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import java.io.Serializable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class A2aServerPromotionPermissionServiceStub extends RecordingPermissionService {

    private final Set<DeniedResourceScope> deniedResourceScopes = ConcurrentHashMap.newKeySet();

    public void deny(long id, String resourceType, String scope) {
        deniedResourceScopes.add(new DeniedResourceScope(String.valueOf(id), resourceType, scope));
    }

    @Override
    public boolean hasResourceScope(Serializable id, String resourceType, String scope) {
        boolean granted = super.hasResourceScope(id, resourceType, scope);

        if (deniedResourceScopes.contains(new DeniedResourceScope(String.valueOf(id), resourceType, scope))) {
            return false;
        }

        return granted;
    }

    @Override
    public void reset() {
        super.reset();

        deniedResourceScopes.clear();
    }

    private record DeniedResourceScope(String id, String resourceType, String scope) {
    }
}

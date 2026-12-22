/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
record AppContent(
    String uuid, String name, @Nullable String description, AppKind kind, AppNeeds needs,
    Map<String, String> workflowLabels, @Nullable ByteChefAppSourceContent source) {
}

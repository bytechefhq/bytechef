/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import org.jspecify.annotations.Nullable;

/**
 * A column value the server fills in on create, so the app cannot choose it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppServerSetValue(AppServerSetValueType type, @Nullable Object value) {
}

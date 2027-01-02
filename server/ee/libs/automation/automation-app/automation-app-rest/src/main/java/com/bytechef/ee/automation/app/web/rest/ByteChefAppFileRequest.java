/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.ee.automation.app.table.AppFilePurpose;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
record ByteChefAppFileRequest(String key, long rowId, String column, AppFilePurpose purpose) {
}

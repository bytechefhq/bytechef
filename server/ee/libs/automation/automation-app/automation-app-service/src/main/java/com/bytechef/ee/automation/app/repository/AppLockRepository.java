/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
interface AppLockRepository {

    void lockProject(long projectId);

    void lockSourceAssetFile(long assetFileId);
}

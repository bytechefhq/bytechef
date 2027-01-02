/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.file.storage;

import com.bytechef.file.storage.domain.FileEntry;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface OrganizationTemplateFileStorage {

    void deleteFile(FileEntry fileEntry);

    byte[] readFileToBytes(FileEntry fileEntry);

    FileEntry storeFileContent(String filename, byte[] data);
}

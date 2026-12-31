/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.file.storage;

import com.bytechef.file.storage.domain.FileEntry;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppFileStorage {

    void deleteChatFile(FileEntry fileEntry);

    void deleteIcon(FileEntry fileEntry);

    void deleteSource(FileEntry fileEntry);

    byte[] readChatFile(FileEntry fileEntry);

    byte[] readIcon(FileEntry fileEntry);

    byte[] readSource(FileEntry fileEntry);

    FileEntry storeChatFile(String filename, byte[] content);

    FileEntry storeIcon(String filename, byte[] content);

    FileEntry storeSource(byte[] content);
}

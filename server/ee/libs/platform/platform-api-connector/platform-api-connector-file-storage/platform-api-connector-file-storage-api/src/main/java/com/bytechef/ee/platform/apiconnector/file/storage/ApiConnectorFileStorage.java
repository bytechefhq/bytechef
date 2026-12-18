/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.file.storage;

import com.bytechef.file.storage.domain.FileEntry;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ApiConnectorFileStorage {

    void deleteApiConnectorDefinition(FileEntry fileEntry);

    void deleteApiConnectorSpecification(FileEntry fileEntry);

    String readApiConnectorDefinition(FileEntry fileEntry);

    String readApiConnectorSpecification(FileEntry fileEntry);

    FileEntry storeApiConnectorDefinition(String filename, String definition);

    FileEntry storeApiConnectorSpecification(String filename, String specification);
}

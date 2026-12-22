/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.file.storage;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.service.FileStorageService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OrganizationTemplateFileStorageImpl implements OrganizationTemplateFileStorage {

    private static final String ORGANIZATION_TEMPLATES_DIR = "organization_templates";

    private final FileStorageService fileStorageService;

    @SuppressFBWarnings("EI")
    public OrganizationTemplateFileStorageImpl(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @Override
    public void deleteFile(FileEntry fileEntry) {
        fileStorageService.deleteFile(ORGANIZATION_TEMPLATES_DIR, fileEntry);
    }

    @Override
    public byte[] readFileToBytes(FileEntry fileEntry) {
        return fileStorageService.readFileToBytes(ORGANIZATION_TEMPLATES_DIR, fileEntry);
    }

    @Override
    public FileEntry storeFileContent(String filename, byte[] data) {
        return fileStorageService.storeFileContent(ORGANIZATION_TEMPLATES_DIR, filename, data, true);
    }
}

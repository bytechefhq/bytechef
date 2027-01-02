/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.file.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.file.storage.service.FileStorageService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OrganizationTemplateFileStorageTest {

    private static final String ORGANIZATION_TEMPLATES_DIR = "organization_templates";

    @TempDir
    private Path tempDirPath;

    private FilesystemFileStorageService fileStorageService;
    private OrganizationTemplateFileStorage organizationTemplateFileStorage;

    @BeforeEach
    void beforeEach() {
        fileStorageService = new FilesystemFileStorageService(tempDirPath.toString());

        organizationTemplateFileStorage = new OrganizationTemplateFileStorageImpl(fileStorageService);
    }

    @Test
    void testStoreAndReadFile() {
        byte[] data = "template".getBytes(StandardCharsets.UTF_8);

        FileEntry fileEntry = organizationTemplateFileStorage.storeFileContent("template.zip", data);

        assertThat(fileStorageService.fileExists(ORGANIZATION_TEMPLATES_DIR, fileEntry)).isTrue();
        assertThat(organizationTemplateFileStorage.readFileToBytes(fileEntry)).isEqualTo(data);
    }

    @Test
    void testStoreFileContentGeneratesStorageFilename() {
        FileStorageService mockedFileStorageService = mock(FileStorageService.class);
        byte[] data = "template".getBytes(StandardCharsets.UTF_8);

        OrganizationTemplateFileStorage mockedOrganizationTemplateFileStorage =
            new OrganizationTemplateFileStorageImpl(mockedFileStorageService);

        mockedOrganizationTemplateFileStorage.storeFileContent("template.zip", data);

        verify(mockedFileStorageService).storeFileContent(ORGANIZATION_TEMPLATES_DIR, "template.zip", data, true);
    }

    @Test
    void testDeleteFile() {
        FileEntry fileEntry = organizationTemplateFileStorage.storeFileContent("template.zip", new byte[] {
            1, 2, 3
        });

        organizationTemplateFileStorage.deleteFile(fileEntry);

        assertThat(fileStorageService.fileExists(ORGANIZATION_TEMPLATES_DIR, fileEntry)).isFalse();
    }
}

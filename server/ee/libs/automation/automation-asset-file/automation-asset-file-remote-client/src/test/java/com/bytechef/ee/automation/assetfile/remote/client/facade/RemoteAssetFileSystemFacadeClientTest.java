/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.ee.automation.assetfile.remote.client.service.RemoteAssetFileTagServiceClient;
import com.bytechef.ee.automation.assetfile.remote.grpc.AssetFileRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.tag.domain.Tag;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteAssetFileSystemFacadeClientTest {

    private final AssetFileSystemFacade assetFileSystemFacade = mock(AssetFileSystemFacade.class);
    private final AssetFileTagService assetFileTagService = mock(AssetFileTagService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteAssetFileSystemFacadeClient remoteAssetFileSystemFacadeClient;
    private RemoteAssetFileTagServiceClient remoteAssetFileTagServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new AssetFileRemoteServiceGrpcServer(assetFileSystemFacade, assetFileTagService), List.of(), List.of());

        FixedGrpcChannels fixedGrpcChannels = new FixedGrpcChannels(inProcessGrpc.channel());

        remoteAssetFileSystemFacadeClient = new RemoteAssetFileSystemFacadeClient(fixedGrpcChannels);
        remoteAssetFileTagServiceClient = new RemoteAssetFileTagServiceClient(fixedGrpcChannels);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testCreateFromUpload() {
        AssetFile assetFile = createAssetFile();

        when(assetFileSystemFacade.createFromUpload(eq(1L), eq(2), eq("a.txt"), eq("text/plain"), any()))
            .thenAnswer(invocation -> {
                InputStream inputStream = invocation.getArgument(4);

                assertThat(inputStream).hasContent("content");

                return assetFile;
            });

        assertThat(
            remoteAssetFileSystemFacadeClient.createFromUpload(
                1L, 2, "a.txt", "text/plain",
                new ByteArrayInputStream("content".getBytes(StandardCharsets.UTF_8))))
                    .usingRecursiveComparison()
                    .isEqualTo(assetFile);
    }

    @Test
    void testDownloadContentInWorkspace() {
        when(assetFileSystemFacade.downloadContentInWorkspace(3L, 1L, 2))
            .thenReturn(new ByteArrayInputStream("content".getBytes(StandardCharsets.UTF_8)));

        assertThat(remoteAssetFileSystemFacadeClient.downloadContentInWorkspace(3L, 1L, 2)).hasContent("content");
    }

    @Test
    void testExceptionsOfTheFacadeReachTheCaller() {
        when(assetFileSystemFacade.findByIdInWorkspace(3L, 1L, 2))
            .thenThrow(new AssetFileNotFoundException("Asset file 3 not found"));
        when(assetFileSystemFacade.updateContentInWorkspace(eq(3L), eq(1L), eq(2), isNull(), any()))
            .thenThrow(new AssetFileQuotaExceededException("The file is too large", 2, 1));

        assertThatThrownBy(() -> remoteAssetFileSystemFacadeClient.findByIdInWorkspace(3L, 1L, 2))
            .isInstanceOf(AssetFileNotFoundException.class)
            .hasMessage("Asset file 3 not found");
        assertThatThrownBy(
            () -> remoteAssetFileSystemFacadeClient.updateContentInWorkspace(
                3L, 1L, 2, null, InputStream.nullInputStream()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("The file is too large");
    }

    @Test
    void testFindAllByWorkspaceIdAndEnvironment() {
        AssetFile assetFile = createAssetFile();

        when(assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(1L, 2, List.of(7L)))
            .thenReturn(List.of(assetFile));

        assertThat(remoteAssetFileSystemFacadeClient.findAllByWorkspaceIdAndEnvironment(1L, 2, List.of(7L)))
            .usingRecursiveComparison()
            .isEqualTo(List.of(assetFile));
    }

    @Test
    void testGetAllTags() {
        when(assetFileTagService.getAllTags(1L)).thenReturn(List.of(new Tag(7L, "report")));

        assertThat(remoteAssetFileTagServiceClient.getAllTags(1L))
            .extracting(Tag::getId, Tag::getName)
            .containsExactly(tuple(7L, "report"));
    }

    private static AssetFile createAssetFile() {
        AssetFile assetFile = new AssetFile();

        assetFile.setCreatedBy("admin");
        assetFile.setCreatedDate(Instant.parse("2026-01-02T03:04:05.123456Z"));
        assetFile.setEnvironment(Environment.PRODUCTION);
        assetFile.setFile(new FileEntry("a.txt", "txt", "text/plain", "jdbc://a.txt"));
        assetFile.setId(3L);
        assetFile.setMimeType("text/plain");
        assetFile.setName("a.txt");
        assetFile.setSizeBytes(7);
        assetFile.setSource(AssetFileSource.AI_GENERATED);
        assetFile.setTagIds(List.of(7L));
        assetFile.setVersion(4);
        assetFile.setWorkspaceId(1L);

        return assetFile;
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.remote.grpc;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RemoteAssetFile;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RemoteAssetFileTag;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RemoteAssetFileTags;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RemoteAssetFiles;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.tag.domain.Tag;
import java.time.Instant;
import java.util.List;
import org.apache.commons.lang3.Validate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AssetFileProtoMapper {

    private AssetFileProtoMapper() {
    }

    public static AssetFile toAssetFile(RemoteAssetFile remoteAssetFile) {
        AssetFile assetFile = new AssetFile();

        assetFile.setEnvironment(Environment.values()[remoteAssetFile.getEnvironment()]);
        assetFile.setId(remoteAssetFile.getId());
        assetFile.setName(remoteAssetFile.getName());
        assetFile.setSizeBytes(remoteAssetFile.getSizeBytes());
        assetFile.setSource(AssetFileSource.valueOf(remoteAssetFile.getSource()));
        assetFile.setTagIds(remoteAssetFile.getTagIdsList());
        assetFile.setVersion(remoteAssetFile.getVersion());
        assetFile.setWorkspaceId(remoteAssetFile.getWorkspaceId());

        if (remoteAssetFile.hasCreatedBy()) {
            assetFile.setCreatedBy(remoteAssetFile.getCreatedBy());
        }

        if (remoteAssetFile.hasCreatedDate()) {
            assetFile.setCreatedDate(Instant.parse(remoteAssetFile.getCreatedDate()));
        }

        if (remoteAssetFile.hasDescription()) {
            assetFile.setDescription(remoteAssetFile.getDescription());
        }

        if (remoteAssetFile.hasFileEntry()) {
            assetFile.setFile(FileEntry.parse(remoteAssetFile.getFileEntry()));
        }

        if (remoteAssetFile.hasLastModifiedBy()) {
            assetFile.setLastModifiedBy(remoteAssetFile.getLastModifiedBy());
        }

        if (remoteAssetFile.hasLastModifiedDate()) {
            assetFile.setLastModifiedDate(Instant.parse(remoteAssetFile.getLastModifiedDate()));
        }

        if (remoteAssetFile.hasMimeType()) {
            assetFile.setMimeType(remoteAssetFile.getMimeType());
        }

        if (remoteAssetFile.hasPublicLinkToken()) {
            assetFile.setPublicLinkToken(remoteAssetFile.getPublicLinkToken());
        }

        return assetFile;
    }

    public static List<AssetFile> toAssetFiles(RemoteAssetFiles remoteAssetFiles) {
        return remoteAssetFiles.getAssetFilesList()
            .stream()
            .map(AssetFileProtoMapper::toAssetFile)
            .toList();
    }

    public static RemoteAssetFile toProto(AssetFile assetFile) {
        AssetFileSource source = assetFile.getSource();

        RemoteAssetFile.Builder builder = RemoteAssetFile.newBuilder()
            .addAllTagIds(assetFile.getTagIds())
            .setEnvironment(Math.toIntExact(assetFile.getEnvironmentId()))
            .setId(assetFile.getId())
            .setName(assetFile.getName())
            .setSizeBytes(assetFile.getSizeBytes())
            .setSource(source.name())
            .setVersion(assetFile.getVersion())
            .setWorkspaceId(assetFile.getWorkspaceId());

        String createdBy = assetFile.getCreatedBy();

        if (createdBy != null) {
            builder.setCreatedBy(createdBy);
        }

        Instant createdDate = assetFile.getCreatedDate();

        if (createdDate != null) {
            builder.setCreatedDate(createdDate.toString());
        }

        String description = assetFile.getDescription();

        if (description != null) {
            builder.setDescription(description);
        }

        FileEntry fileEntry = assetFile.getFile();

        if (fileEntry != null) {
            builder.setFileEntry(fileEntry.toId());
        }

        String lastModifiedBy = assetFile.getLastModifiedBy();

        if (lastModifiedBy != null) {
            builder.setLastModifiedBy(lastModifiedBy);
        }

        Instant lastModifiedDate = assetFile.getLastModifiedDate();

        if (lastModifiedDate != null) {
            builder.setLastModifiedDate(lastModifiedDate.toString());
        }

        String mimeType = assetFile.getMimeType();

        if (mimeType != null) {
            builder.setMimeType(mimeType);
        }

        String publicLinkToken = assetFile.getPublicLinkToken();

        if (publicLinkToken != null) {
            builder.setPublicLinkToken(publicLinkToken);
        }

        return builder.build();
    }

    public static RemoteAssetFiles toProto(List<AssetFile> assetFiles) {
        return RemoteAssetFiles.newBuilder()
            .addAllAssetFiles(
                assetFiles.stream()
                    .map(AssetFileProtoMapper::toProto)
                    .toList())
            .build();
    }

    public static RemoteAssetFileTags toTagsProto(List<Tag> tags) {
        RemoteAssetFileTags.Builder builder = RemoteAssetFileTags.newBuilder();

        for (Tag tag : tags) {
            builder.addTags(
                RemoteAssetFileTag.newBuilder()
                    .setId(Validate.notNull(tag.getId(), "id"))
                    .setName(tag.getName()));
        }

        return builder.build();
    }

    public static List<Tag> toTags(RemoteAssetFileTags remoteAssetFileTags) {
        return remoteAssetFileTags.getTagsList()
            .stream()
            .map(remoteAssetFileTag -> new Tag(remoteAssetFileTag.getId(), remoteAssetFileTag.getName()))
            .toList();
    }
}

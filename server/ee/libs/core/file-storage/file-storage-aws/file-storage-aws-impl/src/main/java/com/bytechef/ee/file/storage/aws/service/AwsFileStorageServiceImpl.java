/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.file.storage.aws.service;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.file.storage.aws.AwsFileStorageService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.domain.VersionedFileContent;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.awspring.cloud.s3.S3Resource;
import io.awspring.cloud.s3.S3Template;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AwsFileStorageServiceImpl implements AwsFileStorageService {

    private static final Base64.Decoder MIME_DECODER = Base64.getMimeDecoder();
    private static final int CONFLICT_STATUS_CODE = 409;
    private static final int PRECONDITION_FAILED_STATUS_CODE = 412;
    private static final String URL_PREFIX = "s3://";

    private final S3Client s3Client;
    private final S3Template s3Template;
    private final String bucketName;

    @SuppressFBWarnings("EI")
    public AwsFileStorageServiceImpl(S3Client s3Client, S3Template s3Template, String bucketName) {
        this.s3Client = s3Client;
        this.s3Template = s3Template;
        this.bucketName = bucketName;
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public void deleteFile(String directory, FileEntry fileEntry) {
        if (fileEntry == null) {
            return;
        }

        String key = toKey(fileEntry, directory);

        if (key == null) {
            findObject(directory, fileEntry.getName())
                .ifPresent(s3Resource -> s3Template.deleteObject(
                    bucketName, Objects.requireNonNull(s3Resource.getFilename())));

            return;
        }

        if (s3Template.objectExists(bucketName, key)) {
            s3Template.deleteObject(bucketName, key);
        }
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public boolean fileExists(String directory, FileEntry fileEntry) throws FileStorageException {
        return s3Template.objectExists(bucketName, resolveKey(fileEntry));
    }

    @Override
    public boolean fileExists(String directory, String filename) throws FileStorageException {
        String key = combinePaths(directory, filename);

        return s3Template.listObjects(bucketName, key)
            .stream()
            .map(S3Resource::getFilename)
            .anyMatch(key::equals);
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public long getContentLength(String directory, FileEntry fileEntry) throws FileStorageException {
        S3Resource s3Resource = resolveResource(fileEntry);

        return s3Resource.contentLength();
    }

    @Override
    public FileEntry getFileEntry(String directory, String filename) {
        S3Resource s3Resource = getObject(directory, filename);

        return new FileEntry(filename, URL_PREFIX + bucketName + "/" + s3Resource.getFilename());
    }

    @Override
    public Set<FileEntry> getFileEntries(String directory) throws FileStorageException {
        String prefix = StringUtils.stripEnd(combinePaths(directory, null), "/") + "/";

        ListObjectsV2Request listObjectsV2Request = ListObjectsV2Request.builder()
            .bucket(bucketName)
            .prefix(prefix)
            .build();

        return s3Client.listObjectsV2Paginator(listObjectsV2Request)
            .contents()
            .stream()
            .map(S3Object::key)
            .filter(Objects::nonNull)
            .filter(key -> !key.endsWith("/"))
            .map(key -> new FileEntry(
                key.substring(key.lastIndexOf('/') + 1), URL_PREFIX + bucketName + "/" + key))
            .collect(Collectors.toSet());
    }

    @Override
    public URL getFileEntryURL(String directory, FileEntry fileEntry) {
        S3Resource s3Resource = resolveResource(fileEntry);

        try {
            return s3Resource.getURL();
        } catch (IOException e) {
            throw new RuntimeException(
                "Unable to get URL for file %s in directory %s".formatted(fileEntry.getName(), directory), e);
        }
    }

    @Override
    public InputStream getInputStream(String directory, FileEntry fileEntry) {
        return new ByteArrayInputStream(readFileToBytes(directory, fileEntry));
    }

    @Override
    public OutputStream getOutputStream(String directory, FileEntry fileEntry) throws FileStorageException {
        return getOutputStream(directory, fileEntry, false);
    }

    @Override
    public OutputStream getOutputStream(String directory, FileEntry fileEntry, boolean append)
        throws FileStorageException {

        byte[] existingContent = append ? readFileToBytes(directory, fileEntry) : null;

        S3Resource s3Resource = resolveResource(fileEntry);

        try {
            OutputStream outputStream = EncodingUtils.base64EncodingOutputStream(s3Resource.getOutputStream());

            if (existingContent != null) {
                outputStream.write(existingContent);
            }

            return outputStream;
        } catch (IOException | SdkException exception) {
            throw new FileStorageException(
                "Unable to get output stream for file %s in directory %s".formatted(fileEntry.getName(), directory),
                exception);
        }
    }

    @Override
    public byte[] readFileToBytes(String directory, FileEntry fileEntry) throws FileStorageException {
        S3Resource s3Resource = resolveResource(fileEntry);

        try (InputStream inputStream = s3Resource.getInputStream()) {
            return MIME_DECODER.decode(inputStream.readAllBytes());
        } catch (IOException | SdkException | IllegalArgumentException exception) {
            throw new FileStorageException(
                "Unable to read file %s in directory %s".formatted(fileEntry.getName(), directory), exception);
        }
    }

    @Override
    public String readFileToString(String directory, FileEntry fileEntry) throws FileStorageException {
        byte[] bytes = readFileToBytes(directory, fileEntry);

        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public String getType() {
        return ApplicationProperties.FileStorage.Provider.AWS.name();
    }

    @Override
    public boolean isStoredIn(String directory, FileEntry fileEntry) {
        String urlPrefix = URL_PREFIX + bucketName + "/";
        String url = fileEntry.getUrl();

        if (!url.startsWith(urlPrefix) || url.contains("/../")) {
            return false;
        }

        String key = url.substring(urlPrefix.length());
        String directoryPrefix = StringUtils.stripEnd(combinePaths(directory, null), "/") + "/";

        if (key.startsWith(directoryPrefix)) {
            return true;
        }

        String currentTenantId = TenantContext.getCurrentTenantId();

        if (!currentTenantId.equals(TenantContext.DEFAULT_TENANT_ID)) {
            return false;
        }

        String tenantRelativeKey = StringUtils.substringAfter(key, "/");

        return tenantRelativeKey.startsWith(directoryPrefix.substring(currentTenantId.length() + 1));
    }

    @Override
    public FileEntry storeFileContent(String directory, String filename, byte[] data) throws FileStorageException {
        return doStoreFileContent(directory, filename, data, false);
    }

    @Override
    public FileEntry storeFileContent(String directory, String filename, byte[] data, boolean generateFilename)
        throws FileStorageException {

        return doStoreFileContent(directory, filename, data, generateFilename);
    }

    @Override
    public FileEntry storeFileContent(String directory, String filename, String data) {
        return storeFileContent(directory, filename, data.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public FileEntry storeFileContent(String directory, String filename, String data, boolean generateFilename)
        throws FileStorageException {

        return storeFileContent(directory, filename, data.getBytes(StandardCharsets.UTF_8), generateFilename);
    }

    @Override
    public FileEntry storeFileContent(String directory, String filename, InputStream inputStream)
        throws FileStorageException {

        try {
            return storeFileContent(directory, filename, inputStream.readAllBytes());
        } catch (IOException e) {
            throw new RuntimeException(
                "Unable to store file %s in directory %s".formatted(filename, directory), e);
        }
    }

    @Override
    public FileEntry storeFileContent(
        String directory, String filename, InputStream inputStream, boolean generateFilename)
        throws FileStorageException {

        try {
            return storeFileContent(directory, filename, inputStream.readAllBytes(), generateFilename);
        } catch (IOException e) {
            throw new RuntimeException(
                "Unable to store file %s in directory %s".formatted(filename, directory), e);
        }
    }

    @Override
    public Optional<VersionedFileContent> readFileContentVersioned(String directory, String filename)
        throws FileStorageException {

        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
            .bucket(bucketName)
            .key(combinePaths(directory, filename))
            .build();

        try {
            ResponseBytes<GetObjectResponse> responseBytes = s3Client.getObjectAsBytes(getObjectRequest);

            return Optional.of(
                new VersionedFileContent(
                    MIME_DECODER.decode(responseBytes.asByteArrayUnsafe()), responseBytes.response()
                        .eTag()));
        } catch (NoSuchKeyException noSuchKeyException) {
            return Optional.empty();
        } catch (SdkException | IllegalArgumentException exception) {
            throw new FileStorageException(
                "Unable to read file %s in directory %s".formatted(filename, directory), exception);
        }
    }

    @Override
    public boolean storeFileContentIfVersion(
        String directory, String filename, byte[] data, @Nullable String expectedVersion)
        throws FileStorageException {

        PutObjectRequest.Builder putObjectRequestBuilder = PutObjectRequest.builder()
            .bucket(bucketName)
            .key(combinePaths(directory, filename));

        if (expectedVersion == null) {
            putObjectRequestBuilder.ifNoneMatch("*");
        } else {
            putObjectRequestBuilder.ifMatch(expectedVersion);
        }

        try {
            s3Client.putObject(
                putObjectRequestBuilder.build(), RequestBody.fromBytes(Base64.getEncoder()
                    .encode(data)));

            return true;
        } catch (S3Exception s3Exception) {
            if (isConditionNotMet(s3Exception)) {
                return false;
            }

            throw new FileStorageException(
                "Unable to store file %s in directory %s".formatted(filename, directory), s3Exception);
        }
    }

    private static boolean isConditionNotMet(S3Exception s3Exception) {
        int statusCode = s3Exception.statusCode();

        return s3Exception instanceof NoSuchKeyException || statusCode == PRECONDITION_FAILED_STATUS_CODE ||
            statusCode == CONFLICT_STATUS_CODE;
    }

    private FileEntry doStoreFileContent(String directory, String filename, byte[] data, boolean generateFilename) {
        String storageFilename = generateFilename ? generateUniqueFilename(filename) : filename;

        String path = combinePaths(directory, storageFilename);

        s3Template.store(bucketName, path, data);

        return new FileEntry(filename, URL_PREFIX + bucketName + "/" + path);
    }

    private S3Resource getObject(String directoryPath, String filename) {
        return findObject(directoryPath, filename)
            .orElseThrow(() -> new FileStorageException("File %s doesn't exist".formatted(filename)));
    }

    private S3Resource resolveResource(FileEntry fileEntry) {
        String key = resolveKey(fileEntry);

        if (!s3Template.objectExists(bucketName, key)) {
            throw new FileStorageException("File %s doesn't exist".formatted(fileEntry.getName()));
        }

        return s3Template.download(bucketName, key);
    }

    private @Nullable String toKey(FileEntry fileEntry, String directory) {
        String url = fileEntry.getUrl();
        String urlPrefix = URL_PREFIX + bucketName + "/";

        if (!url.startsWith(urlPrefix)) {
            return null;
        }

        String key = url.substring(urlPrefix.length());
        String directoryPrefix = StringUtils.stripEnd(combinePaths(directory, null), "/") + "/";

        return key.startsWith(directoryPrefix) ? key : null;
    }

    private String resolveKey(FileEntry fileEntry) {
        String prefix = URL_PREFIX + bucketName + "/";
        String url = fileEntry.getUrl();

        if (!url.startsWith(prefix)) {
            throw new FileStorageException("Invalid file URL: " + url);
        }

        return url.substring(prefix.length());
    }

    private static String generateUniqueFilename(String filename) {
        String name = filename.substring(filename.lastIndexOf('/') + 1);
        int dotIndex = name.lastIndexOf('.');
        UUID uuid = UUID.randomUUID();

        return dotIndex > 0 ? uuid + name.substring(dotIndex) : uuid.toString();
    }

    private Optional<S3Resource> findObject(String directoryPath, String filename) {
        String key = combinePaths(directoryPath, filename);

        return s3Template.listObjects(bucketName, key)
            .stream()
            .filter(s3Resource -> key.equals(s3Resource.getFilename()))
            .findFirst();
    }

    private static String combinePaths(String directory, String filename) {
        directory = StringUtils.replace(directory.replaceAll("[^0-9a-zA-Z/_!\\-.*'()]", ""), " ", "");

        String path = TenantContext.getCurrentTenantId() + "/" + directory;

        if (filename != null) {
            path += "/" + filename;
        }

        return path;
    }
}

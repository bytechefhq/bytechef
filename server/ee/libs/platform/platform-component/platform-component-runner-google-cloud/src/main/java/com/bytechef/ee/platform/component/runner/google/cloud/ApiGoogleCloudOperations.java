/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.FileContent;
import com.google.api.client.http.HttpBackOffIOExceptionHandler;
import com.google.api.client.http.HttpBackOffUnsuccessfulResponseHandler;
import com.google.api.client.http.HttpIOExceptionHandler;
import com.google.api.client.http.HttpRequest;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.http.HttpResponseException;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.HttpUnsuccessfulResponseHandler;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.ExponentialBackOff;
import com.google.api.services.batch.v1.Batch;
import com.google.api.services.batch.v1.model.Job;
import com.google.api.services.batch.v1.model.ListJobsResponse;
import com.google.api.services.batch.v1.model.ListTasksResponse;
import com.google.api.services.batch.v1.model.Task;
import com.google.api.services.compute.Compute;
import com.google.api.services.compute.model.Instance;
import com.google.api.services.compute.model.InstanceList;
import com.google.api.services.compute.model.Metadata;
import com.google.api.services.compute.model.Operation;
import com.google.api.services.compute.model.SerialPortOutput;
import com.google.api.services.logging.v2.Logging;
import com.google.api.services.logging.v2.model.ListLogEntriesRequest;
import com.google.api.services.logging.v2.model.ListLogEntriesResponse;
import com.google.api.services.logging.v2.model.LogEntry;
import com.google.api.services.run.v2.CloudRun;
import com.google.api.services.run.v2.model.GoogleCloudRunV2CancelExecutionRequest;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Execution;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Job;
import com.google.api.services.run.v2.model.GoogleCloudRunV2ListJobsResponse;
import com.google.api.services.run.v2.model.GoogleCloudRunV2ListTasksResponse;
import com.google.api.services.run.v2.model.GoogleCloudRunV2RunJobRequest;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Task;
import com.google.api.services.run.v2.model.GoogleLongrunningOperation;
import com.google.api.services.storage.Storage;
import com.google.auth.ServiceAccountSigner;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
final class ApiGoogleCloudOperations implements GoogleCloudOperations {

    private static final String APPLICATION_NAME = "ByteChef";
    private static final int CONNECT_TIMEOUT_MILLIS = 20_000;
    private static final Set<String> IDEMPOTENT_METHODS = Set.of("GET", "PUT", "DELETE", "HEAD");
    private static final int PAGE_SIZE = 100;
    private static final int READ_TIMEOUT_MILLIS = 120_000;
    private static final int TOO_MANY_REQUESTS = 429;

    private final Batch batch;
    private final CloudRun cloudRun;
    private final Compute compute;
    private final Logging logging;
    private final Storage storage;
    private final HttpTransport httpTransport;
    private final GoogleCloudStorageUrlSigner urlSigner;

    ApiGoogleCloudOperations(GoogleCloudConnectionSettings connectionSettings, String region) {
        this(newTransport(), connectionSettings.credentials(), region, null);
    }

    /**
     * @param rootUrl replaces the address of every API; for tests against an emulator
     */
    ApiGoogleCloudOperations(
        HttpTransport httpTransport, ServiceAccountCredentials serviceAccountCredentials, String region,
        @Nullable String rootUrl) {

        this(httpTransport, serviceAccountCredentials, serviceAccountCredentials, region, rootUrl);
    }

    ApiGoogleCloudOperations(
        HttpTransport httpTransport, GoogleCredentials googleCredentials, ServiceAccountSigner serviceAccountSigner,
        String region, @Nullable String rootUrl) {

        JsonFactory jsonFactory = GsonFactory.getDefaultInstance();
        HttpRequestInitializer requestInitializer = requestInitializer(
            googleCredentials.createScoped("https://www.googleapis.com/auth/cloud-platform"));

        Batch.Builder batchBuilder = new Batch.Builder(httpTransport, jsonFactory, requestInitializer)
            .setApplicationName(APPLICATION_NAME);
        CloudRun.Builder cloudRunBuilder = new CloudRun.Builder(httpTransport, jsonFactory, requestInitializer)
            .setApplicationName(APPLICATION_NAME)
            .setRootUrl("https://" + region + "-run.googleapis.com/");
        Compute.Builder computeBuilder = new Compute.Builder(httpTransport, jsonFactory, requestInitializer)
            .setApplicationName(APPLICATION_NAME);
        Logging.Builder loggingBuilder = new Logging.Builder(httpTransport, jsonFactory, requestInitializer)
            .setApplicationName(APPLICATION_NAME);
        Storage.Builder storageBuilder = new Storage.Builder(httpTransport, jsonFactory, requestInitializer)
            .setApplicationName(APPLICATION_NAME);

        if (rootUrl != null) {
            batchBuilder.setRootUrl(rootUrl);
            cloudRunBuilder.setRootUrl(rootUrl);
            computeBuilder.setRootUrl(rootUrl);
            loggingBuilder.setRootUrl(rootUrl);
            storageBuilder.setRootUrl(rootUrl);
        }

        this.httpTransport = httpTransport;
        this.batch = batchBuilder.build();
        this.cloudRun = cloudRunBuilder.build();
        this.compute = computeBuilder.build();
        this.logging = loggingBuilder.build();
        this.storage = storageBuilder.build();
        this.urlSigner = new GoogleCloudStorageUrlSigner(serviceAccountSigner, Clock.systemUTC());
    }

    @Override
    public void putObject(String bucket, String object, Path file) throws IOException {
        Storage.Objects.Insert insert = storage.objects()
            .insert(bucket, null, new FileContent("application/octet-stream", file.toFile()))
            .setName(object);

        insert.execute();
    }

    @Override
    public @Nullable InputStream getObject(String bucket, String object) throws IOException {
        try {
            return storage.objects()
                .get(bucket, object)
                .executeMediaAsInputStream();
        } catch (IOException exception) {
            if (isNotFound(exception)) {
                return null;
            }

            throw exception;
        }
    }

    @Override
    public boolean objectExists(String bucket, String object) throws IOException {
        return orNull(() -> storage.objects()
            .get(bucket, object)
            .execute()) != null;
    }

    @Override
    public void deleteObject(String bucket, String object) throws IOException {
        orNull(() -> storage.objects()
            .delete(bucket, object)
            .execute());
    }

    @Override
    public String signUrl(String method, String bucket, String object, Duration validity) {
        return urlSigner.sign(method, bucket, object, validity);
    }

    @Override
    public List<String> readLog(String projectId, String filter, int maxLines) throws IOException {
        ListLogEntriesResponse listLogEntriesResponse = logging.entries()
            .list(new ListLogEntriesRequest()
                .setResourceNames(List.of("projects/" + projectId))
                .setFilter(filter)
                .setOrderBy("timestamp desc")
                .setPageSize(maxLines))
            .execute();

        List<LogEntry> logEntries = listLogEntriesResponse.getEntries();

        if (logEntries == null) {
            return List.of();
        }

        List<String> lines = new ArrayList<>();

        for (LogEntry logEntry : logEntries.reversed()) {
            String textPayload = logEntry.getTextPayload();

            if (textPayload != null) {
                lines.add(textPayload.stripTrailing());

                continue;
            }

            Map<String, Object> jsonPayload = logEntry.getJsonPayload();

            if (jsonPayload != null) {
                lines.add(GsonFactory.getDefaultInstance()
                    .toString(jsonPayload));
            }
        }

        return lines;
    }

    @Override
    public Job createBatchJob(String parent, String jobId, Job job) throws IOException {
        return batch.projects()
            .locations()
            .jobs()
            .create(parent, job)
            .setJobId(jobId)
            .execute();
    }

    @Override
    public @Nullable Job getBatchJob(String name) throws IOException {
        return orNull(() -> batch.projects()
            .locations()
            .jobs()
            .get(name)
            .execute());
    }

    @Override
    public List<Job> listBatchJobs(String parent, String filter) throws IOException {
        List<Job> jobs = new ArrayList<>();
        String pageToken = null;

        do {
            ListJobsResponse listJobsResponse = batch.projects()
                .locations()
                .jobs()
                .list(parent)
                .setFilter(filter)
                .setPageSize(PAGE_SIZE)
                .setPageToken(pageToken)
                .execute();

            addAll(jobs, listJobsResponse.getJobs());

            pageToken = listJobsResponse.getNextPageToken();
        } while (hasNext(pageToken));

        return jobs;
    }

    @Override
    public List<Task> listBatchTasks(String taskGroupName) throws IOException {
        ListTasksResponse listTasksResponse = batch.projects()
            .locations()
            .jobs()
            .taskGroups()
            .tasks()
            .list(taskGroupName)
            .execute();

        List<Task> tasks = listTasksResponse.getTasks();

        return tasks == null ? List.of() : tasks;
    }

    @Override
    public void deleteBatchJob(String name) throws IOException {
        orNull(() -> batch.projects()
            .locations()
            .jobs()
            .delete(name)
            .execute());
    }

    @Override
    public GoogleLongrunningOperation createRunJob(String parent, String jobId, GoogleCloudRunV2Job job)
        throws IOException {

        return cloudRun.projects()
            .locations()
            .jobs()
            .create(parent, job)
            .setJobId(jobId)
            .execute();
    }

    @Override
    public GoogleLongrunningOperation runJob(String name) throws IOException {
        return cloudRun.projects()
            .locations()
            .jobs()
            .run(name, new GoogleCloudRunV2RunJobRequest())
            .execute();
    }

    @Override
    public GoogleLongrunningOperation getRunOperation(String name) throws IOException {
        return cloudRun.projects()
            .locations()
            .operations()
            .get(name)
            .execute();
    }

    @Override
    public @Nullable GoogleCloudRunV2Job getRunJob(String name) throws IOException {
        return orNull(() -> cloudRun.projects()
            .locations()
            .jobs()
            .get(name)
            .execute());
    }

    @Override
    public List<GoogleCloudRunV2Job> listRunJobs(String parent) throws IOException {
        List<GoogleCloudRunV2Job> jobs = new ArrayList<>();
        String pageToken = null;

        do {
            GoogleCloudRunV2ListJobsResponse listJobsResponse = cloudRun.projects()
                .locations()
                .jobs()
                .list(parent)
                .setPageSize(PAGE_SIZE)
                .setPageToken(pageToken)
                .execute();

            addAll(jobs, listJobsResponse.getJobs());

            pageToken = listJobsResponse.getNextPageToken();
        } while (hasNext(pageToken));

        return jobs;
    }

    @Override
    public @Nullable GoogleCloudRunV2Execution getRunExecution(String name) throws IOException {
        return orNull(() -> cloudRun.projects()
            .locations()
            .jobs()
            .executions()
            .get(name)
            .execute());
    }

    @Override
    public List<GoogleCloudRunV2Task> listRunTasks(String executionName) throws IOException {
        GoogleCloudRunV2ListTasksResponse listTasksResponse = cloudRun.projects()
            .locations()
            .jobs()
            .executions()
            .tasks()
            .list(executionName)
            .execute();

        List<GoogleCloudRunV2Task> tasks = listTasksResponse.getTasks();

        return tasks == null ? List.of() : tasks;
    }

    @Override
    public void cancelRunExecution(String name) throws IOException {
        orNull(() -> cloudRun.projects()
            .locations()
            .jobs()
            .executions()
            .cancel(name, new GoogleCloudRunV2CancelExecutionRequest())
            .execute());
    }

    @Override
    public void deleteRunJob(String name) throws IOException {
        orNull(() -> cloudRun.projects()
            .locations()
            .jobs()
            .delete(name)
            .execute());
    }

    @Override
    public Operation insertInstance(String projectId, String zone, Instance instance) throws IOException {
        return compute.instances()
            .insert(projectId, zone, instance)
            .execute();
    }

    @Override
    public Operation getZoneOperation(String projectId, String zone, String name) throws IOException {
        return compute.zoneOperations()
            .get(projectId, zone, name)
            .execute();
    }

    @Override
    public @Nullable Instance getInstance(String projectId, String zone, String name) throws IOException {
        return orNull(() -> compute.instances()
            .get(projectId, zone, name)
            .execute());
    }

    @Override
    public List<Instance> listInstances(String projectId, String zone, String filter) throws IOException {
        List<Instance> instances = new ArrayList<>();
        String pageToken = null;

        do {
            InstanceList instanceList = compute.instances()
                .list(projectId, zone)
                .setFilter(filter)
                .setMaxResults((long) PAGE_SIZE)
                .setPageToken(pageToken)
                .execute();

            addAll(instances, instanceList.getItems());

            pageToken = instanceList.getNextPageToken();
        } while (hasNext(pageToken));

        return instances;
    }

    @Override
    public Operation setInstanceMetadata(String projectId, String zone, String name, Metadata metadata)
        throws IOException {

        return compute.instances()
            .setMetadata(projectId, zone, name, metadata)
            .execute();
    }

    @Override
    public Operation startInstance(String projectId, String zone, String name) throws IOException {
        return compute.instances()
            .start(projectId, zone, name)
            .execute();
    }

    @Override
    public Operation resetInstance(String projectId, String zone, String name) throws IOException {
        return compute.instances()
            .reset(projectId, zone, name)
            .execute();
    }

    @Override
    public void stopInstance(String projectId, String zone, String name) throws IOException {
        orNull(() -> compute.instances()
            .stop(projectId, zone, name)
            .execute());
    }

    @Override
    public void deleteInstance(String projectId, String zone, String name) throws IOException {
        orNull(() -> compute.instances()
            .delete(projectId, zone, name)
            .execute());
    }

    @Override
    public String readSerialPort(String projectId, String zone, String name) throws IOException {
        SerialPortOutput serialPortOutput = orNull(() -> compute.instances()
            .getSerialPortOutput(projectId, zone, name)
            .execute());

        return serialPortOutput == null || serialPortOutput.getContents() == null
            ? "" : serialPortOutput.getContents();
    }

    @Override
    public void close() {
        try {
            httpTransport.shutdown();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not close the Google Cloud client", exception);
        }
    }

    private static <T> void addAll(List<T> items, @Nullable List<T> page) {
        if (page != null) {
            items.addAll(page);
        }
    }

    private static boolean hasNext(@Nullable String pageToken) {
        return pageToken != null && !pageToken.isEmpty();
    }

    private static boolean isNotFound(IOException exception) {
        return exception instanceof HttpResponseException httpResponseException &&
            httpResponseException.getStatusCode() == HttpURLConnection.HTTP_NOT_FOUND;
    }

    private static HttpTransport newTransport() {
        try {
            return GoogleNetHttpTransport.newTrustedTransport();
        } catch (GeneralSecurityException | IOException exception) {
            throw new IllegalStateException("Could not create the Google Cloud client", exception);
        }
    }

    @Nullable
    private static <T> T orNull(ApiCall<T> apiCall) throws IOException {
        try {
            return apiCall.execute();
        } catch (GoogleJsonResponseException exception) {
            if (isNotFound(exception)) {
                return null;
            }

            throw exception;
        }
    }

    /**
     * Authorizes every request, and repeats one that is safe to repeat when the API is busy or the connection drops. A
     * POST is sent once, since the first one may have started a job.
     */
    private static HttpRequestInitializer requestInitializer(GoogleCredentials googleCredentials) {
        HttpCredentialsAdapter httpCredentialsAdapter = new HttpCredentialsAdapter(googleCredentials);

        return httpRequest -> {
            httpCredentialsAdapter.initialize(httpRequest);

            httpRequest.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            httpRequest.setReadTimeout(READ_TIMEOUT_MILLIS);
            httpRequest.setUnsuccessfulResponseHandler(responseHandler(httpCredentialsAdapter));
            httpRequest.setIOExceptionHandler(ioExceptionHandler());
        };
    }

    /**
     * The request's method is not set yet when the initializer runs, so the handlers read it when they are called. A
     * backoff counts its time from when it was made, so every request needs handlers of its own.
     */
    private static HttpIOExceptionHandler ioExceptionHandler() {
        HttpBackOffIOExceptionHandler backOffHandler = new HttpBackOffIOExceptionHandler(new ExponentialBackOff());

        return (httpRequest, supportsRetry) -> isIdempotent(httpRequest) &&
            backOffHandler.handleIOException(httpRequest, supportsRetry);
    }

    private static boolean isIdempotent(HttpRequest httpRequest) {
        return IDEMPOTENT_METHODS.contains(httpRequest.getRequestMethod());
    }

    private static HttpUnsuccessfulResponseHandler responseHandler(HttpCredentialsAdapter httpCredentialsAdapter) {
        HttpBackOffUnsuccessfulResponseHandler backOffHandler =
            new HttpBackOffUnsuccessfulResponseHandler(new ExponentialBackOff())
                .setBackOffRequired(httpResponse -> {
                    int statusCode = httpResponse.getStatusCode();

                    return statusCode == TOO_MANY_REQUESTS || statusCode / 100 == 5;
                });

        return (httpRequest, httpResponse, supportsRetry) -> {
            if (httpCredentialsAdapter.handleResponse(httpRequest, httpResponse, supportsRetry)) {
                return true;
            }

            return isIdempotent(httpRequest) &&
                backOffHandler.handleResponse(httpRequest, httpResponse, supportsRetry);
        };
    }

    @FunctionalInterface
    private interface ApiCall<T> {

        T execute() throws IOException;
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.atlas.execution.remote.grpc;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.RemoteExecutionError;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.RemoteFileEntry;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.RemoteJob;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.RemoteJobParameters;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.RemoteTaskExecution;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.RemoteTaskExecutions;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.ResumeJobRequest;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.bytechef.ee.remote.grpc.ProtoJsonMapper;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 */
public class AtlasExecutionProtoMapper {

    private final JsonBytes jsonBytes;
    private final ProtoJsonMapper protoJsonMapper;
    private final TaskExecutionProtoMapper taskExecutionProtoMapper;

    public AtlasExecutionProtoMapper(ObjectMapper objectMapper) {
        this.protoJsonMapper = new ProtoJsonMapper(
            objectMapper.rebuild()
                .addMixIn(Job.class, NoArgsCreatorMixIn.class)
                .addMixIn(JobParametersDTO.class, NoArgsCreatorMixIn.class)
                .build());
        this.jsonBytes = new JsonBytes(objectMapper);
        this.taskExecutionProtoMapper = new TaskExecutionProtoMapper(objectMapper);
    }

    public ExecutionError toExecutionError(RemoteExecutionError remoteExecutionError) {
        return protoJsonMapper.toObject(remoteExecutionError, ExecutionError.class);
    }

    public FileEntry toFileEntry(RemoteFileEntry remoteFileEntry) {
        return protoJsonMapper.toObject(remoteFileEntry, FileEntry.class);
    }

    public Job toJob(RemoteJob remoteJob) {
        return protoJsonMapper.toObject(remoteJob, Job.class);
    }

    public ResumeJobRequest toResumeJobRequest(
        long jobId, @Nullable Long taskExecutionId, @Nullable Map<String, ?> data) {

        ResumeJobRequest.Builder builder = ResumeJobRequest.newBuilder()
            .setJobId(jobId)
            .setData(jsonBytes.write(data));

        if (taskExecutionId != null) {
            builder.setTaskExecutionId(taskExecutionId);
        }

        return builder.build();
    }

    public @Nullable Map<String, Object> toResumeData(ResumeJobRequest resumeJobRequest) {
        return jsonBytes.readMap(resumeJobRequest.getData());
    }

    public JobParametersDTO toJobParametersDTO(RemoteJobParameters remoteJobParameters) {
        return protoJsonMapper.toObject(remoteJobParameters, JobParametersDTO.class);
    }

    public RemoteExecutionError toProto(ExecutionError executionError) {
        return protoJsonMapper.toProto(executionError, RemoteExecutionError.newBuilder());
    }

    public RemoteFileEntry toProto(FileEntry fileEntry) {
        return protoJsonMapper.toProto(fileEntry, RemoteFileEntry.newBuilder());
    }

    public RemoteJob toProto(Job job) {
        return protoJsonMapper.toProto(job, RemoteJob.newBuilder());
    }

    public RemoteJobParameters toProto(JobParametersDTO jobParametersDTO) {
        return protoJsonMapper.toProto(jobParametersDTO, RemoteJobParameters.newBuilder());
    }

    public RemoteTaskExecution toProto(TaskExecution taskExecution) {
        return taskExecutionProtoMapper.toProto(taskExecution);
    }

    public RemoteTaskExecutions toRemoteTaskExecutions(List<TaskExecution> taskExecutions) {
        RemoteTaskExecutions.Builder builder = RemoteTaskExecutions.newBuilder();

        for (TaskExecution taskExecution : taskExecutions) {
            builder.addTaskExecutions(toProto(taskExecution));
        }

        return builder.build();
    }

    public TaskExecution toTaskExecution(RemoteTaskExecution remoteTaskExecution) {
        return taskExecutionProtoMapper.toTaskExecution(remoteTaskExecution);
    }

    public List<TaskExecution> toTaskExecutions(RemoteTaskExecutions remoteTaskExecutions) {
        return remoteTaskExecutions.getTaskExecutionsList()
            .stream()
            .map(this::toTaskExecution)
            .toList();
    }

    private abstract static class NoArgsCreatorMixIn {

        @JsonCreator
        NoArgsCreatorMixIn() {
        }
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.task.remote.client.listener;

import com.bytechef.ee.automation.task.remote.grpc.proto.ApprovalTaskEventRemoteServiceGrpc;
import com.bytechef.ee.automation.task.remote.grpc.proto.ApprovalTaskEventRemoteServiceGrpc.ApprovalTaskEventRemoteServiceBlockingStub;
import com.bytechef.ee.automation.task.remote.grpc.proto.JobApprovalClosedRequest;
import com.bytechef.ee.automation.task.remote.grpc.proto.JobResumedRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tells configuration-app, which stores the approval tasks, that the run behind a task was resumed or no longer waits.
 * A lost event is corrected by the reconciliation sweep of configuration-app.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteApprovalTaskEventListener {

    private static final String CONFIGURATION_APP = "configuration-app";

    private static final Logger log = LoggerFactory.getLogger(RemoteApprovalTaskEventListener.class);

    private final GrpcChannels grpcChannels;

    public RemoteApprovalTaskEventListener(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Async("workerExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onJobApprovalClosed(JobApprovalClosedEvent jobApprovalClosedEvent) {
        try {
            getStub().recordJobApprovalClosed(
                JobApprovalClosedRequest.newBuilder()
                    .setJobId(jobApprovalClosedEvent.jobId())
                    .build());
        } catch (RuntimeException exception) {
            log.warn(
                "Could not tell {} that job {} no longer waits on an approval", CONFIGURATION_APP,
                jobApprovalClosedEvent.jobId(), exception);
        }
    }

    @Async("workerExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onJobResumed(JobResumedEvent jobResumedEvent) {
        try {
            getStub().recordJobResumed(
                JobResumedRequest.newBuilder()
                    .setJobResumeId(jobResumedEvent.jobResumeId())
                    .build());
        } catch (RuntimeException exception) {
            log.warn("Could not tell {} that a job was resumed", CONFIGURATION_APP, exception);
        }
    }

    private ApprovalTaskEventRemoteServiceBlockingStub getStub() {
        return ApprovalTaskEventRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}

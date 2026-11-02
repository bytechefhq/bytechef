/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.task.remote.grpc;

import com.bytechef.ee.automation.task.remote.grpc.proto.ApprovalTaskEventRemoteServiceGrpc;
import com.bytechef.ee.automation.task.remote.grpc.proto.EventRecorded;
import com.bytechef.ee.automation.task.remote.grpc.proto.JobApprovalClosedRequest;
import com.bytechef.ee.automation.task.remote.grpc.proto.JobResumedRequest;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Publishes the job events of other apps in the app that stores the approval tasks. They are published in a transaction
 * because the listeners that close an approval task run after a commit.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApprovalTaskEventRemoteServiceGrpcServer
    extends ApprovalTaskEventRemoteServiceGrpc.ApprovalTaskEventRemoteServiceImplBase {

    private final ApplicationEventPublisher applicationEventPublisher;
    private final TransactionOperations transactionOperations;

    @SuppressFBWarnings("EI")
    public ApprovalTaskEventRemoteServiceGrpcServer(
        ApplicationEventPublisher applicationEventPublisher, TransactionOperations transactionOperations) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.transactionOperations = transactionOperations;
    }

    @Override
    public void recordJobApprovalClosed(
        JobApprovalClosedRequest request, StreamObserver<EventRecorded> responseObserver) {

        publish(new JobApprovalClosedEvent(request.getJobId()), responseObserver);
    }

    @Override
    public void recordJobResumed(JobResumedRequest request, StreamObserver<EventRecorded> responseObserver) {
        publish(new JobResumedEvent(request.getJobResumeId()), responseObserver);
    }

    private void publish(Object event, StreamObserver<EventRecorded> responseObserver) {
        transactionOperations.executeWithoutResult(
            transactionStatus -> applicationEventPublisher.publishEvent(event));

        responseObserver.onNext(EventRecorded.getDefaultInstance());
        responseObserver.onCompleted();
    }
}

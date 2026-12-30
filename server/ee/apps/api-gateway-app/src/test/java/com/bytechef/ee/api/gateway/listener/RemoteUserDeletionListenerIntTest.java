/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.api.gateway.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.user.remote.grpc.proto.UserDeletingRequest;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserDeletingResponse;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserEventRemoteServiceGrpc;
import com.bytechef.ee.remote.grpc.interceptor.ServiceTokenServerInterceptor;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest
@ActiveProfiles("testint")
@Import({
    PostgreSQLContainerConfiguration.class, RedisContainerConfiguration.class
})
class RemoteUserDeletionListenerIntTest {

    private static final String LOGIN = "deleted@localhost.com";
    private static final RecordingUserEventService RECORDING_USER_EVENT_SERVICE = new RecordingUserEventService();

    private static Server configurationServer;

    @Autowired
    private UserService userService;

    @AfterAll
    static void afterAll() {
        configurationServer.shutdownNow();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        try {
            configurationServer = NettyServerBuilder.forPort(0)
                .addService(
                    ServerInterceptors.intercept(
                        RECORDING_USER_EVENT_SERVICE, new ServiceTokenServerInterceptor("test-service-token")))
                .build()
                .start();
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }

        registry.add(
            "bytechef.remote.grpc.targets.configuration-app", () -> "localhost:" + configurationServer.getPort());
    }

    @BeforeEach
    void beforeEach() {
        RECORDING_USER_EVENT_SERVICE.reset();

        if (userService.fetchUserByLogin(LOGIN)
            .isEmpty()) {

            AdminUserDTO adminUserDTO = new AdminUserDTO();

            adminUserDTO.setEmail(LOGIN);
            adminUserDTO.setLogin(LOGIN);

            userService.registerUser(adminUserDTO, "secret-password");
        }
    }

    @Test
    void testDeletingAUserTellsConfigurationApp() {
        User user = userService.getUser(LOGIN);

        userService.delete(LOGIN);

        assertThat(RECORDING_USER_EVENT_SERVICE.userIds).containsExactly(user.getId());
        assertThat(userService.fetchUserByLogin(LOGIN)).isEmpty();
    }

    @Test
    void testTheUserStaysWhenConfigurationAppFails() {
        RECORDING_USER_EVENT_SERVICE.failing = true;

        assertThatThrownBy(() -> userService.delete(LOGIN)).isInstanceOf(StatusRuntimeException.class);

        assertThat(userService.fetchUserByLogin(LOGIN)).isPresent();
    }

    private static class RecordingUserEventService extends UserEventRemoteServiceGrpc.UserEventRemoteServiceImplBase {

        private final List<Long> userIds = new CopyOnWriteArrayList<>();
        private volatile boolean failing;

        @Override
        public void recordUserDeleting(
            UserDeletingRequest request, StreamObserver<UserDeletingResponse> responseObserver) {

            if (failing) {
                responseObserver.onError(Status.INTERNAL.asRuntimeException());

                return;
            }

            userIds.add(request.getUserId());

            responseObserver.onNext(UserDeletingResponse.getDefaultInstance());
            responseObserver.onCompleted();
        }

        private void reset() {
            failing = false;

            userIds.clear();
        }
    }
}

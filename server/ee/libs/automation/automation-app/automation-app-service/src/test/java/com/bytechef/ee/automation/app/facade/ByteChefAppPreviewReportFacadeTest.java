/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppPreviewMessageType;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppPreviewMessageService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppPreviewReportFacadeTest {

    private static final ByteChefAppPreviewReportDTO FAILED_REPORT = new ByteChefAppPreviewReportDTO(
        "a".repeat(64), State.FAILED, List.of(new PreviewError(Place.RUNTIME, null, 3, null, "broken")));
    private static final ByteChefAppPreviewReportDTO RUNNING_REPORT = new ByteChefAppPreviewReportDTO(
        "a".repeat(64), State.RUNNING, List.of());
    private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");

    private final AppInstanceService appInstanceService = mock(AppInstanceService.class);
    private final AppPreviewMessageService appPreviewMessageService = mock(AppPreviewMessageService.class);
    private final Clock clock = Clock.fixed(START, ZoneOffset.UTC);
    private final UserService userService = mock(UserService.class);

    private ByteChefAppPreviewReportFacadeImpl byteChefAppPreviewReportFacade;

    @BeforeEach
    void beforeEach() {
        User user = new User();

        user.setId(5L);

        when(appInstanceService.fetchAppInstance(anyLong())).thenAnswer(invocation -> {
            AppInstance appInstance = new AppInstance();

            appInstance.setAppId(invocation.getArgument(0));
            appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);

            return Optional.of(appInstance);
        });
        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));

        byteChefAppPreviewReportFacade = new ByteChefAppPreviewReportFacadeImpl(
            appInstanceService, appPreviewMessageService, clock, userService);
    }

    @Test
    void testReportIsReadBackForOneHour() {
        when(appPreviewMessageService.fetchContent(
            1L, 5L, AppPreviewMessageType.REPORT, FAILED_REPORT.sha256(), START.minus(Duration.ofHours(1))))
                .thenReturn(Optional.of(JsonUtils.write(FAILED_REPORT)));

        assertThat(byteChefAppPreviewReportFacade.getReport(1L, FAILED_REPORT.sha256())).contains(FAILED_REPORT);
        assertThat(byteChefAppPreviewReportFacade.getReport(2L, FAILED_REPORT.sha256())).isEmpty();
    }

    @Test
    void testReportSaysWhetherItHasErrors() {
        byteChefAppPreviewReportFacade.report(1L, FAILED_REPORT);

        verify(appPreviewMessageService).saveMessage(
            1L, 5L, AppPreviewMessageType.REPORT, FAILED_REPORT.sha256(), JsonUtils.write(FAILED_REPORT), true,
            START);

        byteChefAppPreviewReportFacade.report(1L, RUNNING_REPORT);

        verify(appPreviewMessageService).saveMessage(
            1L, 5L, AppPreviewMessageType.REPORT, RUNNING_REPORT.sha256(), JsonUtils.write(RUNNING_REPORT), false,
            START);
    }

    @Test
    void testAnAskingPreviewKeepsTheErrorsOfTheLastHour() {
        ByteChefAppPreviewReportDTO askingReport = new ByteChefAppPreviewReportDTO(
            "a".repeat(64), State.ASKING, List.of());

        byteChefAppPreviewReportFacade.report(1L, askingReport);

        verify(appPreviewMessageService).saveMessageUnlessErrors(
            1L, 5L, AppPreviewMessageType.REPORT, askingReport.sha256(), JsonUtils.write(askingReport), START,
            START.minus(Duration.ofHours(1)));
        verifyNoMoreInteractions(appPreviewMessageService);
    }
}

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
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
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

    private static final ByteChefAppPreviewReportDTO REPORT = new ByteChefAppPreviewReportDTO(
        "a".repeat(64), State.RUNNING, List.of());
    private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");

    private final AppInstanceService appInstanceService = mock(AppInstanceService.class);
    private final Clock clock = mock(Clock.class);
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
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.millis()).thenReturn(START.toEpochMilli());
        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));

        byteChefAppPreviewReportFacade = new ByteChefAppPreviewReportFacadeImpl(
            appInstanceService, userService, clock);
    }

    @Test
    void testReportIsKeptForOneHour() {
        byteChefAppPreviewReportFacade.report(1L, REPORT);

        setElapsed(Duration.ofMinutes(59));

        assertThat(byteChefAppPreviewReportFacade.getReport(1L, REPORT.sha256())).contains(REPORT);

        setElapsed(Duration.ofMinutes(60));

        assertThat(byteChefAppPreviewReportFacade.getReport(1L, REPORT.sha256())).isEmpty();
        assertThat(byteChefAppPreviewReportFacade.getReportCount()).isZero();
    }

    @Test
    void testTheOldestReportsMakeRoomForNewOnes() {
        for (long appId = 1; appId <= ByteChefAppPreviewReportFacadeImpl.MAX_REPORTS; appId++) {
            setElapsed(Duration.ofMillis(appId));

            byteChefAppPreviewReportFacade.report(appId, REPORT);
        }

        setElapsed(Duration.ofSeconds(5));

        byteChefAppPreviewReportFacade.report(1L, REPORT);

        for (long appId = 2001; appId <= 2100; appId++) {
            byteChefAppPreviewReportFacade.report(appId, REPORT);

            assertThat(byteChefAppPreviewReportFacade.getReport(appId, REPORT.sha256())).isPresent();
        }

        assertThat(byteChefAppPreviewReportFacade.getReportCount())
            .isEqualTo(ByteChefAppPreviewReportFacadeImpl.MAX_REPORTS);
        assertThat(byteChefAppPreviewReportFacade.getReport(1L, REPORT.sha256())).isPresent();
        assertThat(byteChefAppPreviewReportFacade.getReport(2L, REPORT.sha256())).isEmpty();
        assertThat(byteChefAppPreviewReportFacade.getReport(101L, REPORT.sha256())).isEmpty();
        assertThat(byteChefAppPreviewReportFacade.getReport(102L, REPORT.sha256())).isPresent();
        assertThat(byteChefAppPreviewReportFacade.getReport(2001L, REPORT.sha256())).isPresent();
    }

    @Test
    void testAnAskingPreviewIsReportedButKeepsTheErrorsOfItsSource() {
        ByteChefAppPreviewReportDTO askingReport = new ByteChefAppPreviewReportDTO(
            REPORT.sha256(), State.ASKING, List.of());
        ByteChefAppPreviewReportDTO failedReport = new ByteChefAppPreviewReportDTO(
            REPORT.sha256(), State.FAILED, List.of(new PreviewError(Place.RUNTIME, null, null, null, "broken")));

        byteChefAppPreviewReportFacade.report(1L, askingReport);

        assertThat(byteChefAppPreviewReportFacade.getReport(1L, REPORT.sha256())).contains(askingReport);

        byteChefAppPreviewReportFacade.report(1L, failedReport);
        byteChefAppPreviewReportFacade.report(1L, askingReport);

        assertThat(byteChefAppPreviewReportFacade.getReport(1L, REPORT.sha256())).contains(failedReport);

        ByteChefAppPreviewReportDTO otherReport = new ByteChefAppPreviewReportDTO(
            "c".repeat(64), State.ASKING, List.of());

        byteChefAppPreviewReportFacade.report(1L, otherReport);

        assertThat(byteChefAppPreviewReportFacade.getReport(1L, otherReport.sha256())).contains(otherReport);
    }

    @Test
    void testReportOfAnotherTenantIsEmpty() {
        TenantContext.runWithTenantId("first", () -> byteChefAppPreviewReportFacade.report(1L, REPORT));

        assertThat(getReportOfTenant("first")).contains(REPORT);
        assertThat(getReportOfTenant("second")).isEmpty();
    }

    private Optional<ByteChefAppPreviewReportDTO> getReportOfTenant(String tenantId) {
        return TenantContext.callWithTenantId(
            tenantId, () -> byteChefAppPreviewReportFacade.getReport(1L, REPORT.sha256()));
    }

    private void setElapsed(Duration duration) {
        Instant instant = START.plus(duration);

        when(clock.millis()).thenReturn(instant.toEpochMilli());
    }
}

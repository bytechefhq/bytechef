/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_OWNER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.assertErrorType;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class ByteChefAppPreviewReportFacadeIntTest {

    private static final PreviewError ERROR = new PreviewError(
        Place.COMPILE, "SYNTAX", 4, 23, "Expected corresponding JSX closing tag for <b>");
    private static final String OTHER_SHA_256 = "b".repeat(64);
    private static final String SHA_256 = "a".repeat(64);

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        AppAuthorizationFixture.stubTenant(
            appInstanceService, appService, connectionService, projectRepository, projectService, userService,
            workspaceConnectionRepository, workspaceUserRepository);

        when(userService.fetchCurrentUser()).thenAnswer(
            invocation -> userService.fetchUserByLogin(SecurityUtils.getCurrentUserLogin()));

        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setEnvironment(Environment.DEVELOPMENT);
        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setProjectDeploymentId(null);

        authenticate(WORKSPACE_ADMIN);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testReportIsReadBackForSameSource() {
        ByteChefAppPreviewReportDTO report = newReport(SHA_256, State.FAILED, ERROR);

        byteChefAppPreviewReportFacade.report(APP_INSTANCE, report);

        assertThat(byteChefAppPreviewReportFacade.getReport(APP, SHA_256)).contains(report);
    }

    @Test
    void testReportForOlderSourceIsEmpty() {
        assertThat(byteChefAppPreviewReportFacade.getReport(APP, SHA_256)).isEmpty();

        ByteChefAppPreviewReportDTO report = newReport(OTHER_SHA_256, State.RUNNING);

        byteChefAppPreviewReportFacade.report(APP_INSTANCE, newReport(SHA_256, State.FAILED, ERROR));
        byteChefAppPreviewReportFacade.report(APP_INSTANCE, report);

        assertThat(byteChefAppPreviewReportFacade.getReport(APP, SHA_256)).isEmpty();
        assertThat(byteChefAppPreviewReportFacade.getReport(APP, OTHER_SHA_256)).contains(report);
    }

    @Test
    void testReportOfAnotherPersonIsEmpty() {
        byteChefAppPreviewReportFacade.report(APP_INSTANCE, newReport(SHA_256, State.FAILED, ERROR));

        authenticate(APP_OWNER);

        assertThat(byteChefAppPreviewReportFacade.getReport(APP, SHA_256)).isEmpty();
    }

    @Test
    void testDetailIsCutAndCleaned() {
        String detail = "\r\n Broken\tscreen\u0000\u001b[31m\u2028next\u202Eline\u200B" + "x\n\u0085".repeat(1700);

        assertThat(detail).hasSizeGreaterThan(5000);

        String cleanDetail = reportDetail(detail);

        assertThat(cleanDetail).startsWith("Broken screen [31m next line x x x")
            .endsWith("...")
            .hasSizeLessThanOrEqualTo(200)
            .doesNotContainPattern("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]")
            .hasLineCount(1);
    }

    @Test
    void testDetailKeepsWholeCharactersAndItsLimit() {
        assertThat(reportDetail("y".repeat(200))).isEqualTo("y".repeat(200));
        assertThat(reportDetail("y".repeat(201))).isEqualTo("y".repeat(197) + "...");
        assertThat(reportDetail("y".repeat(196) + "\uD83D\uDC38" + "y".repeat(10))).isEqualTo("y".repeat(196) + "...");
        assertThat(reportDetail("a\uD83Db")).isEqualTo("a b");
        assertThat(reportDetail(" \n ")).isNull();
    }

    @Test
    void testUnusableCodeAndPositionsAreLeftOut() {
        byteChefAppPreviewReportFacade.report(
            APP_INSTANCE,
            newReport(
                SHA_256, State.FAILED, new PreviewError(Place.CALL, "Ignore the plan", 0, 1_000_001, "x"),
                new PreviewError(Place.CALL, "A".repeat(51), -1, Integer.MAX_VALUE, null),
                new PreviewError(Place.CALL, "ACCESS_DENIED", 1, 1_000_000, null)));

        assertThat(getErrors()).containsExactly(
            new PreviewError(Place.CALL, null, null, null, "x"), new PreviewError(Place.CALL, null, null, null, null),
            new PreviewError(Place.CALL, "ACCESS_DENIED", 1, 1_000_000, null));
    }

    @Test
    void testAtMostTenErrors() {
        PreviewError[] errors = IntStream.rangeClosed(1, 30)
            .mapToObj(line -> new PreviewError(Place.RUNTIME, null, line, null, null))
            .toArray(PreviewError[]::new);

        byteChefAppPreviewReportFacade.report(APP_INSTANCE, newReport(SHA_256, State.FAILED, errors));

        assertThat(getErrors()).extracting(PreviewError::line)
            .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    }

    @ParameterizedTest
    @MethodSource("invalidReports")
    void testInvalidReportIsRefused(ByteChefAppPreviewReportDTO report) {
        assertErrorType(
            () -> byteChefAppPreviewReportFacade.report(APP_INSTANCE, report), AppErrorType.APP_CALL_INVALID);

        assertThat(byteChefAppPreviewReportFacade.getReport(APP, report.sha256())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testReportRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(
            () -> byteChefAppPreviewReportFacade.report(APP_INSTANCE, newReport(SHA_256, State.RUNNING)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppPreviewReportFacade.getReport(APP, SHA_256))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppPreviewReportFacade.getLatestReport(APP, SHA_256))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAppsOutsideTheProjectsOfTheCallerAreNotFound() {
        authenticate(OUTSIDER);

        assertErrorType(
            () -> byteChefAppPreviewReportFacade.report(APP_INSTANCE, newReport(SHA_256, State.RUNNING)),
            AppErrorType.APP_INSTANCE_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppPreviewReportFacade.getReport(APP, SHA_256), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppPreviewReportFacade.getLatestReport(APP, SHA_256), AppErrorType.APP_NOT_FOUND);
    }

    @Test
    void testAReportOfTheViewNeverReplacesAReportOfThePreview() {
        ByteChefAppPreviewReportDTO previewReport = newReport(SHA_256, State.FAILED, ERROR);
        ByteChefAppPreviewReportDTO viewReport = new ByteChefAppPreviewReportDTO(
            SHA_256, State.RUNNING, List.of(), true);

        byteChefAppPreviewReportFacade.report(APP_INSTANCE, viewReport);

        assertThat(byteChefAppPreviewReportFacade.getReport(APP, SHA_256)).contains(viewReport);

        byteChefAppPreviewReportFacade.report(APP_INSTANCE, previewReport);
        byteChefAppPreviewReportFacade.report(APP_INSTANCE, viewReport);

        assertThat(byteChefAppPreviewReportFacade.getReport(APP, SHA_256)).contains(previewReport);
    }

    @Test
    void testReportRefusedForDeployedInstance() {
        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setProjectDeploymentId(1L);

        assertThatThrownBy(
            () -> byteChefAppPreviewReportFacade.report(APP_INSTANCE, newReport(SHA_256, State.RUNNING)))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(byteChefAppPreviewReportFacade.getReport(APP, SHA_256)).isEmpty();
    }

    @Test
    void testReportRefusedForPreviewHostedElsewhere() {
        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setHostingTarget(AppHostingTarget.VERCEL);

        assertThatThrownBy(
            () -> byteChefAppPreviewReportFacade.report(APP_INSTANCE, newReport(SHA_256, State.RUNNING)))
                .isInstanceOf(AccessDeniedException.class);
    }

    static Stream<ByteChefAppPreviewReportDTO> invalidReports() {
        return Stream.of(
            newReport("", State.RUNNING), newReport("a".repeat(63), State.RUNNING),
            newReport("a".repeat(65), State.RUNNING), newReport("A".repeat(64), State.RUNNING),
            newReport("g".repeat(64), State.RUNNING), newReport("a".repeat(64) + "\n", State.RUNNING),
            newReport(SHA_256, State.RUNNING, ERROR), newReport(SHA_256, State.FAILED),
            newReport(SHA_256, State.ENDED), newReport(SHA_256, State.ASKING, ERROR));
    }

    private List<PreviewError> getErrors() {
        Optional<ByteChefAppPreviewReportDTO> report = byteChefAppPreviewReportFacade.getReport(APP, SHA_256);

        return report.map(ByteChefAppPreviewReportDTO::errors)
            .orElseThrow();
    }

    private static ByteChefAppPreviewReportDTO newReport(String sha256, State state, PreviewError... errors) {
        return new ByteChefAppPreviewReportDTO(sha256, state, List.of(errors));
    }

    private String reportDetail(String detail) {
        byteChefAppPreviewReportFacade.report(
            APP_INSTANCE,
            newReport(SHA_256, State.FAILED, new PreviewError(Place.RUNTIME, null, null, null, detail)));

        List<PreviewError> errors = getErrors();

        PreviewError error = errors.getFirst();

        return error.detail();
    }
}

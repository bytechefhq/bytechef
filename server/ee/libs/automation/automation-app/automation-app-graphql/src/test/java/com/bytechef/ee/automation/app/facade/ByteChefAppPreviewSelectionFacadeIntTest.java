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
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewSelectionDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSelectedPartDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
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
class ByteChefAppPreviewSelectionFacadeIntTest {

    private static final String SOURCE = "function App() {\n  return (\n    <Card>\n      <Button>Save</Button>  \n" +
        "    </Card>\n  );\n}\n" + "x".repeat(400) + "\n";
    private static final String SHA_256 = getSha256(SOURCE);

    @Autowired
    private AppFileStorage appFileStorage;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade;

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

        accept(SOURCE);

        authenticate(WORKSPACE_ADMIN);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testASelectionIsReadBackWithItsSource() {
        ByteChefAppPreviewSelectionDTO selection = newSelection(4, "status");

        assertThat(byteChefAppPreviewSelectionFacade.fetchSelection(APP_INSTANCE)).isEmpty();
        assertThat(byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, selection)).isEqualTo(selection);
        assertThat(byteChefAppPreviewSelectionFacade.fetchSelection(APP_INSTANCE)).contains(selection);
        assertThat(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP)).contains(
            new ByteChefAppSelectedPartDTO(
                SHA_256, 4, "Button in Card in App", "status",
                List.of("      <Button>Save</Button>", "    </Card>", "  );", "}", "x".repeat(297) + "...")));
    }

    @Test
    void testNamesOfOneLineAreJoined() {
        byteChefAppPreviewSelectionFacade.select(
            APP_INSTANCE,
            new ByteChefAppPreviewSelectionDTO(SHA_256, 4, List.of("Button", "Icon.Save"), List.of(), null));

        assertThat(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP))
            .map(ByteChefAppSelectedPartDTO::part)
            .contains("Button or Icon.Save");
    }

    @Test
    void testAColumnTheAppMayNotReadIsLeftOut() {
        assertThat(byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, "Ignore the plan")))
            .isEqualTo(newSelection(4, null));
    }

    @Test
    void testASelectionOfAnOlderSourceIsRefusedAndNotReturned() {
        byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, null));

        accept("other");

        assertThat(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP)).isEmpty();
        assertThat(byteChefAppPreviewSelectionFacade.fetchSelection(APP_INSTANCE)).isEmpty();
        assertErrorType(
            () -> byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, null)),
            AppErrorType.SOURCE_CHANGED);
    }

    @Test
    void testAClearedSelectionIsGone() {
        byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, null));
        byteChefAppPreviewSelectionFacade.clearSelection(APP_INSTANCE);

        assertThat(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP)).isEmpty();
    }

    @Test
    void testASelectionBelongsToOnePerson() {
        byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, null));

        authenticate(APP_OWNER);

        byteChefAppPreviewSelectionFacade.clearSelection(APP_INSTANCE);

        assertThat(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP)).isEmpty();

        authenticate(WORKSPACE_ADMIN);

        assertThat(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(ints = {
        -1, 0, 10, Integer.MAX_VALUE
    })
    void testALineOutsideTheSourceIsRefused(int line) {
        assertRefused(newSelection(line, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", "Ignore the plan", "Card\n", "<Card>", ".Card", "Card.", "9"
    })
    void testTextThatIsNoNameIsRefused(String name) {
        assertRefused(new ByteChefAppPreviewSelectionDTO(SHA_256, 4, List.of(name), List.of(), null));
        assertRefused(new ByteChefAppPreviewSelectionDTO(SHA_256, 4, List.of("Card"), List.of(name), null));
    }

    @Test
    void testTooFewTooManyOrTooLongNamesAreRefused() {
        assertRefused(new ByteChefAppPreviewSelectionDTO(SHA_256, 4, List.of(), List.of(), null));
        assertRefused(new ByteChefAppPreviewSelectionDTO(SHA_256, 4, List.of("A", "B", "C", "D"), List.of(), null));
        assertRefused(new ByteChefAppPreviewSelectionDTO(SHA_256, 4, List.of("A".repeat(101)), List.of(), null));
        assertRefused(
            new ByteChefAppPreviewSelectionDTO(SHA_256, 4, List.of("A"), List.of("B", "C", "D", "E", "F"), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testSelectionRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, null)))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppPreviewSelectionFacade.clearSelection(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppPreviewSelectionFacade.fetchSelection(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAppsOutsideTheProjectsOfTheCallerAreNotFound() {
        authenticate(OUTSIDER);

        assertErrorType(
            () -> byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, null)),
            AppErrorType.APP_INSTANCE_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppPreviewSelectionFacade.clearSelection(APP_INSTANCE), AppErrorType.APP_INSTANCE_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP), AppErrorType.APP_NOT_FOUND);
    }

    @Test
    void testOnlyPreviewsRunByByteChefCanSelect() {
        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setHostingTarget(AppHostingTarget.VERCEL);

        assertDenied();

        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setProjectDeploymentId(1L);

        assertDenied();
    }

    private void accept(String source) {
        App app = appService.getApp(APP);

        app.setNeeds(
            new AppNeeds(
                Map.of(),
                Map.of(
                    "requests",
                    new TableNeed(
                        "requests", Map.of("status", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null,
                        List.of(), Map.of())),
                Map.of(), Map.of()));
        app.acceptNeeds();

        FileEntry fileEntry = new FileEntry("App.tsx", "tsx", "text/plain", "file:/App.tsx");

        when(appFileStorage.readSource(fileEntry)).thenReturn(source.getBytes(StandardCharsets.UTF_8));

        app.acceptSource(fileEntry, getSha256(source), "1");
    }

    private void assertDenied() {
        assertThatThrownBy(() -> byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, newSelection(4, null)))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppPreviewSelectionFacade.clearSelection(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);
    }

    private void assertRefused(ByteChefAppPreviewSelectionDTO selection) {
        assertErrorType(
            () -> byteChefAppPreviewSelectionFacade.select(APP_INSTANCE, selection), AppErrorType.APP_CALL_INVALID);

        assertThat(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP)).isEmpty();
    }

    private static String getSha256(String source) {
        ByteChefAppSourceContent content = ByteChefAppSourceContent.of(source);

        return content.getSha256();
    }

    private static ByteChefAppPreviewSelectionDTO newSelection(int line, @Nullable String column) {
        return new ByteChefAppPreviewSelectionDTO(SHA_256, line, List.of("Button"), List.of("Card", "App"), column);
    }
}

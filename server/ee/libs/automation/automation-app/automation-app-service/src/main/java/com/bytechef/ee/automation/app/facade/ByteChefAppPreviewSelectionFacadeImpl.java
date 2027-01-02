/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppPreviewMessageType;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewSelectionDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSelectedPartDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppPreviewMessageService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@SuppressFBWarnings(value = "REDOS", justification = "Every part starts with a point, so a name matches in one way")
public class ByteChefAppPreviewSelectionFacadeImpl implements ByteChefAppPreviewSelectionFacade {

    private static final int MAX_NAMES = 3;
    private static final int MAX_PARENTS = 4;
    private static final int MAX_SOURCE_LINE_LENGTH = 300;
    private static final int MAX_SOURCE_LINES = 5;
    private static final Pattern NAME_PATTERN = Pattern.compile(
        "(?=.{1,100}\\z)[A-Za-z_$][A-Za-z0-9_$-]*(\\.[A-Za-z0-9_$]+)*");
    private static final Duration SELECTION_LIFETIME = Duration.ofHours(1);

    private final AppInstanceService appInstanceService;
    private final AppPreviewMessageService appPreviewMessageService;
    private final AppService appService;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final Clock clock;
    private final UserService userService;

    @Autowired
    @SuppressFBWarnings("EI")
    public ByteChefAppPreviewSelectionFacadeImpl(
        AppFileStorage appFileStorage, AppInstanceService appInstanceService,
        AppPreviewMessageService appPreviewMessageService, AppService appService, UserService userService) {

        this(
            appFileStorage, appInstanceService, appPreviewMessageService, appService, Clock.systemUTC(), userService);
    }

    @SuppressFBWarnings("EI")
    ByteChefAppPreviewSelectionFacadeImpl(
        AppFileStorage appFileStorage, AppInstanceService appInstanceService,
        AppPreviewMessageService appPreviewMessageService, AppService appService, Clock clock,
        UserService userService) {

        this.appInstanceService = appInstanceService;
        this.appPreviewMessageService = appPreviewMessageService;
        this.appService = appService;
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.clock = clock;
        this.userService = userService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    public void clearSelection(long appInstanceId) {
        AppInstance appInstance = getPreviewInstance(appInstanceId);

        appPreviewMessageService.deleteMessage(
            appInstance.getAppId(), getCurrentUserId(), AppPreviewMessageType.SELECTION);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public Optional<ByteChefAppSelectedPartDTO> fetchSelectedPart(long appId) {
        App app = appService.getApp(appId);

        return fetchSelection(app).map(selection -> toSelectedPart(selection, readSourceLines(app)));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    public Optional<ByteChefAppPreviewSelectionDTO> fetchSelection(long appInstanceId) {
        AppInstance appInstance = getPreviewInstance(appInstanceId);

        return fetchSelection(appService.getApp(appInstance.getAppId()));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    @SuppressFBWarnings(
        value = "UNSAFE_HASH_EQUALS", justification = "The hash names a version of the source, it is not a secret")
    public ByteChefAppPreviewSelectionDTO select(long appInstanceId, ByteChefAppPreviewSelectionDTO selection) {
        AppInstance appInstance = getPreviewInstance(appInstanceId);

        checkNames(selection.names(), 1, MAX_NAMES, "names");
        checkNames(selection.parents(), 0, MAX_PARENTS, "parents");

        App app = appService.getApp(appInstance.getAppId());

        String sha256 = selection.sha256();

        if (!sha256.equals(app.getAcceptedSourceHash())) {
            throw new ConfigurationException(
                "The app has a newer source. Select the part again when the preview has started it",
                AppErrorType.SOURCE_CHANGED);
        }

        List<String> sourceLines = readSourceLines(app);

        if (selection.line() < 1 || selection.line() > sourceLines.size()) {
            throw new ConfigurationException("'line' is not a line of the source", AppErrorType.APP_CALL_INVALID);
        }

        ByteChefAppPreviewSelectionDTO checkedSelection = new ByteChefAppPreviewSelectionDTO(
            sha256, selection.line(), selection.names(), selection.parents(),
            toKnownColumn(selection.column(), app.getAcceptedNeeds()));

        appPreviewMessageService.saveMessage(
            app.getId(), getCurrentUserId(), AppPreviewMessageType.SELECTION, sha256,
            JsonUtils.write(checkedSelection), false, clock.instant());

        return checkedSelection;
    }

    private static void checkNames(List<String> names, int minSize, int maxSize, String field) {
        boolean valid = names.size() >= minSize && names.size() <= maxSize && names.stream()
            .allMatch(ByteChefAppPreviewSelectionFacadeImpl::isName);

        if (!valid) {
            throw new ConfigurationException(
                "'%s' must hold %s to %s names of elements".formatted(field, minSize, maxSize),
                AppErrorType.APP_CALL_INVALID);
        }
    }

    private Optional<ByteChefAppPreviewSelectionDTO> fetchSelection(App app) {
        String acceptedSha256 = app.getAcceptedSourceHash();

        if (acceptedSha256 == null) {
            return Optional.empty();
        }

        Instant now = clock.instant();

        return appPreviewMessageService
            .fetchContent(
                app.getId(), getCurrentUserId(), AppPreviewMessageType.SELECTION, acceptedSha256,
                now.minus(SELECTION_LIFETIME))
            .map(content -> JsonUtils.read(content, ByteChefAppPreviewSelectionDTO.class));
    }

    private long getCurrentUserId() {
        User user = userService.fetchCurrentUser()
            .orElseThrow(() -> new AccessDeniedException("Access denied"));

        return user.getId();
    }

    private AppInstance getPreviewInstance(long appInstanceId) {
        return appInstanceService.fetchAppInstance(appInstanceId)
            .filter(appInstance -> appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF)
            .filter(AppInstance::isPreview)
            .orElseThrow(() -> new AccessDeniedException("Access denied"));
    }

    private static boolean isName(String name) {
        Matcher matcher = NAME_PATTERN.matcher(name);

        return matcher.matches();
    }

    private List<String> readSourceLines(App app) {
        FileEntry acceptedSourceFile = app.getAcceptedSourceFile();

        if (acceptedSourceFile == null) {
            throw new ConfigurationException(
                "App %s has no accepted source".formatted(app.getId()), AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        ByteChefAppSourceContent content = byteChefAppSourceFiles.read(
            app.getId(), acceptedSourceFile, app.getAcceptedSourceHash(),
            "The accepted source of app %s".formatted(app.getId()));

        return List.of(StringUtils.splitPreserveAllTokens(content.toText(), '\n'));
    }

    private static @Nullable String toKnownColumn(@Nullable String column, @Nullable AppNeeds needs) {
        if (column == null || needs == null) {
            return null;
        }

        Map<String, TableNeed> tables = needs.tables();

        Collection<TableNeed> tableNeeds = tables.values();

        boolean known = tableNeeds.stream()
            .map(TableNeed::columns)
            .anyMatch(columns -> columns.containsKey(column));

        return known ? column : null;
    }

    private static ByteChefAppSelectedPartDTO toSelectedPart(
        ByteChefAppPreviewSelectionDTO selection, List<String> sourceLines) {

        String part = Stream
            .concat(Stream.of(String.join(" or ", selection.names())), selection.parents()
                .stream())
            .collect(Collectors.joining(" in "));

        List<String> partLines = sourceLines.stream()
            .skip(selection.line() - 1L)
            .limit(MAX_SOURCE_LINES)
            .map(sourceLine -> StringUtils.abbreviate(sourceLine.stripTrailing(), MAX_SOURCE_LINE_LENGTH))
            .toList();

        return new ByteChefAppSelectedPartDTO(
            selection.sha256(), selection.line(), part, selection.column(), partLines);
    }
}

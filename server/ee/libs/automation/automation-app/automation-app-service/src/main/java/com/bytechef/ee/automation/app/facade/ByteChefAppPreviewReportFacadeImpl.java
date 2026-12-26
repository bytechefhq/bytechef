/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Policy;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
public class ByteChefAppPreviewReportFacadeImpl implements ByteChefAppPreviewReportFacade {

    static final int MAX_REPORTS = 1000;

    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,49}");
    private static final int MAX_DETAIL_LENGTH = 200;
    private static final int MAX_ERRORS = 10;
    private static final int MAX_POSITION = 1_000_000;
    private static final Duration REPORT_LIFETIME = Duration.ofHours(1);
    private static final Pattern SHA_256_PATTERN = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern UNSAFE_CHARACTERS_PATTERN = Pattern.compile(
        "[\\s\\p{Cc}\\p{Cf}\\p{Cs}\\p{Zs}\\p{Zl}\\p{Zp}]+");

    private final AppInstanceService appInstanceService;
    private final Cache<ReportKey, ByteChefAppPreviewReportDTO> reportCache;
    private final UserService userService;

    @Autowired
    @SuppressFBWarnings("EI")
    public ByteChefAppPreviewReportFacadeImpl(AppInstanceService appInstanceService, UserService userService) {
        this(appInstanceService, userService, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    ByteChefAppPreviewReportFacadeImpl(AppInstanceService appInstanceService, UserService userService, Clock clock) {
        this.appInstanceService = appInstanceService;
        this.reportCache = Caffeine.newBuilder()
            .executor(Runnable::run)
            .expireAfterWrite(REPORT_LIFETIME)
            .ticker(() -> TimeUnit.MILLISECONDS.toNanos(clock.millis()))
            .build();
        this.userService = userService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @SuppressFBWarnings(
        value = "UNSAFE_HASH_EQUALS", justification = "The hash of a source names a version, it is not a secret")
    public Optional<ByteChefAppPreviewReportDTO> getReport(long appId, String sha256) {
        return Optional.ofNullable(reportCache.getIfPresent(getReportKey(appId)))
            .filter(report -> sha256.equals(report.sha256()));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    public void report(long appInstanceId, ByteChefAppPreviewReportDTO report) {
        AppInstance appInstance = appInstanceService.fetchAppInstance(appInstanceId)
            .filter(currentAppInstance -> currentAppInstance.getHostingTarget() == AppHostingTarget.BYTECHEF)
            .filter(AppInstance::isPreview)
            .orElseThrow(() -> new AccessDeniedException("Access denied"));

        putReport(getReportKey(appInstance.getAppId()), toCleanReport(report));
    }

    long getReportCount() {
        reportCache.cleanUp();

        return reportCache.estimatedSize();
    }

    @SuppressFBWarnings(
        value = "UNSAFE_HASH_EQUALS", justification = "The hash of a source names a version, it is not a secret")
    private static boolean hasErrors(@Nullable ByteChefAppPreviewReportDTO report, String sha256) {
        if (report == null || !sha256.equals(report.sha256())) {
            return false;
        }

        List<PreviewError> errors = report.errors();

        return !errors.isEmpty();
    }

    private ReportKey getReportKey(long appId) {
        User user = userService.fetchCurrentUser()
            .orElseThrow(() -> new AccessDeniedException("Access denied"));

        return new ReportKey(TenantContext.getCurrentTenantId(), user.getId(), appId);
    }

    private void putReport(ReportKey reportKey, ByteChefAppPreviewReportDTO report) {
        synchronized (reportCache) {
            if (report.state() == State.ASKING && hasErrors(reportCache.getIfPresent(reportKey), report.sha256())) {
                return;
            }

            reportCache.put(reportKey, report);

            long excessCount = getReportCount() - MAX_REPORTS;

            if (excessCount > 0) {
                removeOldestReports(Math.toIntExact(excessCount));
            }
        }
    }

    private void removeOldestReports(int count) {
        Policy<ReportKey, ByteChefAppPreviewReportDTO> policy = reportCache.policy();

        Policy.FixedExpiration<ReportKey, ByteChefAppPreviewReportDTO> fixedExpiration = policy.expireAfterWrite()
            .orElseThrow();

        Map<ReportKey, ByteChefAppPreviewReportDTO> oldestReports = fixedExpiration.oldest(count);

        reportCache.invalidateAll(oldestReports.keySet());
    }

    private static @Nullable String toCleanCode(@Nullable String code) {
        if (code == null) {
            return null;
        }

        Matcher matcher = CODE_PATTERN.matcher(code);

        return matcher.matches() ? code : null;
    }

    private static @Nullable String toCleanDetail(@Nullable String detail) {
        if (detail == null) {
            return null;
        }

        Matcher matcher = UNSAFE_CHARACTERS_PATTERN.matcher(detail);

        String cleanDetail = StringUtils.trimToNull(matcher.replaceAll(" "));

        if (cleanDetail == null || cleanDetail.length() <= MAX_DETAIL_LENGTH) {
            return cleanDetail;
        }

        int endIndex = MAX_DETAIL_LENGTH - 3;

        if (Character.isHighSurrogate(cleanDetail.charAt(endIndex - 1))) {
            endIndex--;
        }

        return cleanDetail.substring(0, endIndex) + "...";
    }

    private static PreviewError toCleanError(PreviewError error) {
        return new PreviewError(
            error.place(), toCleanCode(error.code()), toCleanPosition(error.line()), toCleanPosition(error.column()),
            toCleanDetail(error.detail()));
    }

    private static @Nullable Integer toCleanPosition(@Nullable Integer position) {
        return position == null || position < 1 || position > MAX_POSITION ? null : position;
    }

    private static ByteChefAppPreviewReportDTO toCleanReport(ByteChefAppPreviewReportDTO report) {
        String sha256 = report.sha256();
        List<PreviewError> errors = report.errors();

        Matcher matcher = SHA_256_PATTERN.matcher(sha256);

        if (!matcher.matches()) {
            throw new ConfigurationException("'sha256' must be a SHA-256", AppErrorType.APP_CALL_INVALID);
        }

        boolean withoutErrors = report.state() == State.RUNNING || report.state() == State.ASKING;

        if (withoutErrors != errors.isEmpty()) {
            throw new ConfigurationException(
                "Only a report that the app is running or waits for the person has no errors",
                AppErrorType.APP_CALL_INVALID);
        }

        List<PreviewError> cleanErrors = errors.stream()
            .limit(MAX_ERRORS)
            .map(ByteChefAppPreviewReportFacadeImpl::toCleanError)
            .toList();

        return new ByteChefAppPreviewReportDTO(sha256, report.state(), cleanErrors);
    }

    private record ReportKey(String tenantId, long userId, long appId) {
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.ClassUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppFacadeGuardsTest {

    private static final Pattern ACCESS_CHECK_PATTERN = Pattern.compile(
        "^@appProjectAccess\\.(checkAppAccess|checkAppInstanceAccess|checkProjectDeploymentAccess)" +
            "\\(#(\\w+)\\) and (.+)$",
        Pattern.DOTALL);

    private static final Set<String> CHECKED_IN_THE_METHOD = Set.of(
        "AppInstanceFacadeImpl.requireAppInstanceInEnvironment");

    private static final Set<String> IDS_OF_OTHER_RESOURCES = Set.of(
        "apiCollectionId", "assetFileId", "connectionId", "deploymentConnectionId", "projectId", "rowId", "userId",
        "workspaceId");

    private static final Set<String> NUMBERS_OTHER_THAN_IDS = Set.of("announcedLength");

    private static final Pattern PARENTHESES_PATTERN = Pattern.compile("\\([^()]*\\)");

    private static final Set<String> USES_OF_THE_APP = Set.of(
        "AppPortalFacadeImpl.getPortalAppIcon", "AppPortalFacadeImpl.recordAppLaunch",
        "AppPortalFacadeImpl.setAppFavorite", "ByteChefAppPublishFacadeImpl.getPublishedSource");

    @Test
    void testEveryMethodOnAnAppOrAnInstanceAsksForTheProjectFirst() {
        List<Class<?>> facadeClasses = getFacadeClasses();

        assertThat(facadeClasses).contains(
            AppApiCollectionFacadeImpl.class, AppDataTableFacadeImpl.class, AppDeploymentFacadeImpl.class,
            AppDraftFacadeImpl.class, AppFacadeImpl.class, AppInstanceFacadeImpl.class, AppPortalFacadeImpl.class,
            AppSharingFacadeImpl.class,
            AppWorkflowFacadeImpl.class, ByteChefAppBuilderFacadeImpl.class,
            ByteChefAppPreviewReportFacadeImpl.class, ByteChefAppPublishFacadeImpl.class,
            ByteChefAppSourceFacadeImpl.class);

        Set<String> exceptions = new TreeSet<>(USES_OF_THE_APP);

        exceptions.addAll(CHECKED_IN_THE_METHOD);

        assertThat(getUnguardedMethodNames(facadeClasses)).containsExactlyElementsOf(exceptions);
    }

    @Test
    void testUnguardedMethodsAreFound() {
        assertThat(getUnguardedMethodNames(List.of(UnguardedFacadeImpl.class))).containsExactly(
            "UnguardedFacadeImpl.alternative", "UnguardedFacadeImpl.checkedLater", "UnguardedFacadeImpl.unannotated",
            "UnguardedFacadeImpl.unchecked", "UnguardedFacadeImpl.wrongCheck", "UnguardedFacadeImpl.wrongId");
    }

    private static List<Class<?>> getFacadeClasses() {
        MockEnvironment environment = new MockEnvironment().withProperty("bytechef.edition", "ee");

        ClassPathScanningCandidateComponentProvider provider = new ClassPathScanningCandidateComponentProvider(
            false, environment);

        provider.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*\\.App\\w*FacadeImpl")));
        provider.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*\\.ByteChefApp\\w*FacadeImpl")));

        List<Class<?>> facadeClasses = new ArrayList<>();

        provider.findCandidateComponents("com.bytechef.ee.automation.app")
            .forEach(beanDefinition -> facadeClasses.add(
                ClassUtils.resolveClassName(String.valueOf(beanDefinition.getBeanClassName()), null)));

        return facadeClasses;
    }

    private static Set<String> getUnguardedMethodNames(List<Class<?>> facadeClasses) {
        Set<String> methodNames = new TreeSet<>();

        for (Class<?> facadeClass : facadeClasses) {
            for (Method method : facadeClass.getDeclaredMethods()) {
                if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !isGuarded(method)) {
                    methodNames.add(facadeClass.getSimpleName() + "." + method.getName());
                }
            }
        }

        return methodNames;
    }

    private static boolean isGuarded(Method method) {
        List<String> idNames = Arrays.stream(method.getParameters())
            .filter(parameter -> parameter.getType() == long.class || parameter.getType() == Long.class)
            .map(Parameter::getName)
            .filter(name -> !IDS_OF_OTHER_RESOURCES.contains(name) && !NUMBERS_OTHER_THAN_IDS.contains(name))
            .toList();

        if (idNames.isEmpty()) {
            return true;
        }

        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        if (preAuthorize == null) {
            return false;
        }

        Matcher matcher = ACCESS_CHECK_PATTERN.matcher(preAuthorize.value());

        return matcher.matches() && isCheckOfTheId(matcher.group(1), matcher.group(2), method) &&
            !hasAlternative(matcher.group(3));
    }

    private static boolean hasAlternative(String expression) {
        String remainder = expression;
        String previousRemainder;

        do {
            previousRemainder = remainder;

            Matcher matcher = PARENTHESES_PATTERN.matcher(previousRemainder);

            remainder = matcher.replaceAll("");
        } while (!remainder.equals(previousRemainder));

        return remainder.contains("||") || remainder.contains(" or ");
    }

    private static boolean isCheckOfTheId(String checkName, String idName, Method method) {
        if (idName.equals("id")) {
            Class<?> facadeClass = method.getDeclaringClass();

            return checkName.equals(
                facadeClass == AppInstanceFacadeImpl.class ? "checkAppInstanceAccess" : "checkAppAccess");
        }

        return switch (checkName) {
            case "checkAppAccess" -> idName.equals("appId");
            case "checkProjectDeploymentAccess" -> idName.equals("projectDeploymentId");
            default -> idName.equals("appInstanceId");
        };
    }

    static class UnguardedFacadeImpl {

        @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasPermission(#appId, 'App', 'APP_VIEW') or " +
            "isAuthenticated()")
        public void alternative(long appId) {
            accept(appId);
        }

        @PreAuthorize("hasPermission(#appId, 'App', 'APP_VIEW') and @appProjectAccess.checkAppAccess(#appId)")
        public void checkedLater(long appId) {
            accept(appId);
        }

        @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and (hasPermission(#appId, 'App', 'APP_VIEW') or " +
            "isAuthenticated())")
        public void guarded(long appId) {
            accept(appId);
        }

        @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'APP_VIEW')")
        public void ofAnotherResource(long workspaceId) {
            accept(workspaceId);
        }

        public void unannotated(long id) {
            accept(id);
        }

        @PreAuthorize("hasPermission(#appDeploymentId, 'AppInstance', 'APP_VIEW')")
        public void unchecked(Long appDeploymentId) {
            accept(appDeploymentId);
        }

        @PreAuthorize("@appProjectAccess.checkAppAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
            "'AppInstance', 'APP_VIEW')")
        public void wrongCheck(long appInstanceId) {
            accept(appInstanceId);
        }

        @PreAuthorize("@appProjectAccess.checkAppAccess(#workspaceId) and hasPermission(#appId, 'App', 'APP_VIEW')")
        public void wrongId(long workspaceId, long appId) {
            accept(workspaceId + appId);
        }

        private static void accept(long id) {
            assertThat(id).isNotNegative();
        }
    }
}

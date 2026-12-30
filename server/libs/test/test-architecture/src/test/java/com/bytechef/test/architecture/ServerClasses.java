/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.test.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.freeze.FreezingArchRule;
import com.tngtech.archunit.library.freeze.TextFileBasedViolationStore;
import com.tngtech.archunit.library.freeze.ViolationStore;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * @author Ivica Cardic
 */
final class ServerClasses {

    static final String CONTROLLER = "org.springframework.stereotype.Controller";
    static final String FACADE_PACKAGE = "com.bytechef..facade..";
    static final String REPOSITORY_PACKAGE = "com.bytechef..repository..";
    static final String SERVICE_PACKAGE = "com.bytechef..service..";

    private static final int MAX_FILE_NAME_LENGTH = 80;

    private ServerClasses() {
    }

    static ArchCondition<JavaClass> callWhenCalling(String requiredMethod, Set<String> methods) {
        return new ArchCondition<>("call " + requiredMethod + " when they call one of " + new TreeSet<>(methods)) {

            @Override
            public void check(JavaClass javaClass, ConditionEvents conditionEvents) {
                Set<String> calledMethods = Stream.<JavaAccess<?>>concat(
                    javaClass.getMethodCallsFromSelf()
                        .stream(),
                    javaClass.getMethodReferencesFromSelf()
                        .stream())
                    .map(ServerClasses::getMethodName)
                    .collect(Collectors.toCollection(TreeSet::new));

                boolean satisfied =
                    calledMethods.contains(requiredMethod) || Collections.disjoint(calledMethods, methods);

                conditionEvents.add(
                    new SimpleConditionEvent(
                        javaClass, satisfied,
                        javaClass.getName() + " calls " + calledMethods + " without " + requiredMethod));
            }
        };
    }

    static void check(ArchRule archRule) {
        archRule.check(Holder.JAVA_CLASSES);
    }

    static void checkFrozen(ArchRule archRule) {
        FreezingArchRule freezingArchRule = FreezingArchRule.freeze(archRule)
            .persistIn(Holder.VIOLATION_STORE);

        freezingArchRule.check(Holder.JAVA_CLASSES);
    }

    static DescribedPredicate<JavaClass> repositoryClasses() {
        return new DescribedPredicate<>("are repositories") {

            @Override
            public boolean test(JavaClass javaClass) {
                String packageName = javaClass.getPackageName();

                boolean repositoryPackage = packageName.startsWith("com.bytechef.") &&
                    (packageName.contains(".repository.") || packageName.endsWith(".repository"));

                return repositoryPackage && !javaClass.isRecord() && !javaClass.isEnum();
            }
        };
    }

    private static String createRuleFileName(String ruleDescription) {
        String fileName = ruleDescription.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-|-$", "");

        if (fileName.length() > MAX_FILE_NAME_LENGTH) {
            fileName = fileName.substring(0, MAX_FILE_NAME_LENGTH)
                .replaceAll("-$", "");
        }

        return fileName + ".txt";
    }

    private static String getMethodName(JavaAccess<?> javaAccess) {
        JavaClass targetOwner = javaAccess.getTargetOwner();

        return targetOwner.getSimpleName() + "." + javaAccess.getName();
    }

    private static final class Holder {

        private static final JavaClasses JAVA_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(location -> !location.contains("/grpc/proto/"))
            .importPackages("com.bytechef");
        private static final ViolationStore VIOLATION_STORE = new TextFileBasedViolationStore(
            ServerClasses::createRuleFileName);
    }
}

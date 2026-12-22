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

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * @author Ivica Cardic
 */
final class PackageCycles {

    private static final String ROOT_PACKAGE_PREFIX = "com.bytechef.";

    private PackageCycles() {
    }

    static ArchCondition<JavaClass> notBeLinkedInACycle() {
        return new ArchCondition<>("not be linked in a cycle") {

            private final Map<String, Set<String>> dependencies = new TreeMap<>();

            @Override
            public void check(JavaClass javaClass, ConditionEvents conditionEvents) {
                String packageName = javaClass.getPackageName();

                for (Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                    JavaClass targetClass = dependency.getTargetClass();

                    String targetPackageName = targetClass.getPackageName();

                    if (targetPackageName.startsWith(ROOT_PACKAGE_PREFIX)) {
                        Set<String> targetPackageNames = dependencies.computeIfAbsent(
                            packageName, key -> new TreeSet<>());

                        targetPackageNames.add(targetPackageName);
                    }
                }
            }

            @Override
            public void finish(ConditionEvents conditionEvents) {
                for (Link link : findLinks(dependencies)) {
                    conditionEvents.add(
                        SimpleConditionEvent.violated(
                            link, "Package %s uses package %s, which leads back to it".formatted(
                                link.source(), link.target())));
                }
            }
        };
    }

    static List<Link> findLinks(Map<String, Set<String>> dependencies) {
        Map<String, Set<String>> reachablePackageNames = new TreeMap<>();

        for (String packageName : dependencies.keySet()) {
            reachablePackageNames.put(packageName, findReachable(packageName, dependencies));
        }

        List<Link> links = new ArrayList<>();

        for (String source : reachablePackageNames.keySet()) {
            for (String target : new TreeSet<>(dependencies.get(source))) {
                Set<String> reachableFromTarget = reachablePackageNames.getOrDefault(target, Set.of());

                if (!source.equals(target) && reachableFromTarget.contains(source)) {
                    links.add(new Link(source, target));
                }
            }
        }

        return links;
    }

    private static Set<String> findReachable(String packageName, Map<String, Set<String>> dependencies) {
        Set<String> reachable = new TreeSet<>();
        List<String> remaining = new ArrayList<>(dependencies.get(packageName));

        while (!remaining.isEmpty()) {
            String current = remaining.removeLast();

            if (reachable.add(current)) {
                remaining.addAll(dependencies.getOrDefault(current, Set.of()));
            }
        }

        return reachable;
    }

    record Link(String source, String target) {
    }
}

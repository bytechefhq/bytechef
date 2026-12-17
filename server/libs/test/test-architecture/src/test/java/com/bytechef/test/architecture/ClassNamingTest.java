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

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ClassNamingTest {

    @Test
    void testFacadeImplementationsAreNamedFacadeImpl() {
        ServerClasses.check(
            classes()
                .that(implementInterfaceNamedWithSuffix("Facade"))
                .should(beNamedAfterTheInterface("Facade"))
                .as(
                    "Classes that implement a *Facade interface are named *FacadeImpl, Remote*Client, or "
                        + "<Variant><Interface> when the interface has several implementations."));
    }

    @Test
    void testServiceImplementationsAreNamedServiceImpl() {
        ServerClasses.checkFrozen(
            classes()
                .that(implementInterfaceNamedWithSuffix("Service"))
                .should(beNamedAfterTheInterface("Service"))
                .as(
                    "Classes that implement a *Service interface are named *ServiceImpl, Remote*Client, or "
                        + "<Variant><Interface> when the interface has several implementations."));
    }

    private static ArchCondition<JavaClass> beNamedAfterTheInterface(String suffix) {
        return new ArchCondition<>("be named *" + suffix + "Impl, Remote*Client or <Variant><Interface>") {

            @Override
            public void check(JavaClass javaClass, ConditionEvents conditionEvents) {
                String simpleName = javaClass.getSimpleName();

                boolean implementationName = simpleName.endsWith(suffix + "Impl");
                boolean remoteClientName = simpleName.startsWith("Remote") && simpleName.endsWith("Client");

                boolean variantName = getInterfaceNames(javaClass, suffix)
                    .stream()
                    .anyMatch(interfaceName -> simpleName.endsWith(interfaceName) &&
                        !simpleName.equals(interfaceName));

                if (!implementationName && !remoteClientName && !variantName) {
                    conditionEvents.add(
                        SimpleConditionEvent.violated(
                            javaClass,
                            "Class <" + javaClass.getName() + "> implements " + getInterfaceNames(javaClass, suffix) +
                                " and is not named after it"));
                }
            }
        };
    }

    private static List<String> getInterfaceNames(JavaClass javaClass, String suffix) {
        return javaClass.getRawInterfaces()
            .stream()
            .filter(rawInterface -> {
                String packageName = rawInterface.getPackageName();
                String simpleName = rawInterface.getSimpleName();

                return packageName.startsWith("com.bytechef") && simpleName.endsWith(suffix);
            })
            .map(JavaClass::getSimpleName)
            .toList();
    }

    private static DescribedPredicate<JavaClass> implementInterfaceNamedWithSuffix(String suffix) {
        return new DescribedPredicate<>("implement a com.bytechef interface named *" + suffix) {

            @Override
            public boolean test(JavaClass javaClass) {
                if (javaClass.isInterface() || javaClass.isAnonymousClass()) {
                    return false;
                }

                List<String> interfaceNames = getInterfaceNames(javaClass, suffix);

                return !interfaceNames.isEmpty();
            }
        };
    }
}

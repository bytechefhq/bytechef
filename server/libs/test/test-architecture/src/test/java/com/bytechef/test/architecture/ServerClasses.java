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

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.freeze.FreezingArchRule;

/**
 * @author Ivica Cardic
 */
final class ServerClasses {

    static final String CONTROLLER = "org.springframework.stereotype.Controller";
    static final String FACADE_PACKAGE = "com.bytechef..facade..";
    static final String REPOSITORY_PACKAGE = "com.bytechef..repository..";
    static final String SERVICE_PACKAGE = "com.bytechef..service..";

    private ServerClasses() {
    }

    static void check(ArchRule archRule) {
        archRule.check(Holder.JAVA_CLASSES);
    }

    static void checkFrozen(ArchRule archRule) {
        FreezingArchRule freezingArchRule = FreezingArchRule.freeze(archRule);

        freezingArchRule.check(Holder.JAVA_CLASSES);
    }

    private static final class Holder {

        private static final JavaClasses JAVA_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.bytechef");
    }
}

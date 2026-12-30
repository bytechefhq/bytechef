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

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ChatModelSourceTest {

    private static final String CATALOG_CHAT_MODEL_FACTORY =
        "com.bytechef.platform.ai.provider.catalog.CatalogChatModelFactory";
    private static final String CHAT_MODEL = "org.springframework.ai.chat.model.ChatModel";
    private static final String COMPONENT_CHAT_MODEL = "com.bytechef.component.ai.llm.ChatModel";
    private static final String[] GUARDED_PACKAGES = {
        "com.bytechef.ai..", "com.bytechef.automation..", "com.bytechef.ee.ai..", "com.bytechef.ee.embedded..",
        "com.bytechef.ee.platform.apiconnector..", "com.bytechef.ee.platform.codeworkflow..",
        "com.bytechef.ee.platform.customcomponent..", "com.bytechef.platform.ai.."
    };

    @Test
    void testAssistantsGetTheirChatModelsFromTheCatalog() {
        ServerClasses.check(
            noClasses().that()
                .resideInAnyPackage(GUARDED_PACKAGES)
                .and()
                .doNotHaveFullyQualifiedName(CATALOG_CHAT_MODEL_FACTORY)
                .should()
                .callMethodWhere(createsComponentChatModel())
                .orShould()
                .callCodeUnitWhere(createsProviderChatModel())
                .because("only a chat model of the catalog applies the guardrails of the workspace"));
    }

    private static DescribedPredicate<JavaMethodCall> createsComponentChatModel() {
        return new DescribedPredicate<>("a component creates a chat model") {

            @Override
            public boolean test(JavaMethodCall javaMethodCall) {
                JavaClass targetOwner = javaMethodCall.getTargetOwner();

                return targetOwner.isAssignableTo(COMPONENT_CHAT_MODEL);
            }
        };
    }

    private static DescribedPredicate<JavaCall<?>> createsProviderChatModel() {
        return new DescribedPredicate<>("a chat model of a provider is used") {

            @Override
            public boolean test(JavaCall<?> javaCall) {
                JavaClass targetOwner = javaCall.getTargetOwner();
                JavaCodeUnit origin = javaCall.getOrigin();

                JavaClass originOwner = origin.getOwner();
                String targetName = targetOwner.getFullName();
                String targetPackageName = targetOwner.getPackageName();

                return targetPackageName.startsWith("org.springframework.ai.") && !targetName.equals(CHAT_MODEL) &&
                    targetOwner.isAssignableTo(CHAT_MODEL) && !targetOwner.equals(originOwner);
            }
        };
    }
}

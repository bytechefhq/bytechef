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
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class ChatModelSourceTest {

    private static final String[] CHAT_MODEL_SOURCES = {
        "com.bytechef.component..", "com.bytechef.platform.ai.provider.catalog"
    };
    private static final String CHAT_MODEL = "org.springframework.ai.chat.model.ChatModel";
    private static final String COMPONENT_CHAT_MODEL = "com.bytechef.component.ai.llm.ChatModel";
    private static final String EMBEDDING_MODEL = "org.springframework.ai.embedding.EmbeddingModel";
    private static final String[] EMBEDDING_MODEL_SOURCES = {
        "com.bytechef.ai.copilot.config", "com.bytechef.component.."
    };

    @Test
    void testAssistantsGetTheirChatModelsFromTheCatalog() {
        ServerClasses.check(
            createRule(createsComponentChatModel(), CHAT_MODEL, CHAT_MODEL_SOURCES)
                .because("only a chat model of the catalog applies the guardrails of the workspace"));
    }

    @Test
    void testEmbeddingModelsAreCreatedOnlyWhereTheirTextIsHandled() {
        ServerClasses.check(
            createRule(createsComponentEmbeddingModel(), EMBEDDING_MODEL, EMBEDDING_MODEL_SOURCES)
                .because("the text of a query must be hidden before a provider embeds it"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "com.bytechef.component..", "com.bytechef.platform.ai.provider.catalog"
    })
    void testChatModelRuleFindsAClassThatCreatesAChatModel(String chatModelSource) {
        assertThat(hasViolation(createRule(createsComponentChatModel(), CHAT_MODEL), chatModelSource)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "com.bytechef.ai.copilot.config", "com.bytechef.component.."
    })
    void testEmbeddingModelRuleFindsAClassThatCreatesAnEmbeddingModel(String embeddingModelSource) {
        assertThat(hasViolation(createRule(createsComponentEmbeddingModel(), EMBEDDING_MODEL), embeddingModelSource))
            .isTrue();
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

    private static DescribedPredicate<JavaMethodCall> createsComponentEmbeddingModel() {
        return new DescribedPredicate<>("a component creates an embedding model") {

            @Override
            public boolean test(JavaMethodCall javaMethodCall) {
                JavaClass targetOwner = javaMethodCall.getTargetOwner();
                AccessTarget.MethodCallTarget target = javaMethodCall.getTarget();

                String targetPackageName = targetOwner.getPackageName();
                JavaClass returnType = target.getRawReturnType();

                return targetPackageName.startsWith("com.bytechef.component.") &&
                    returnType.isAssignableTo(EMBEDDING_MODEL);
            }
        };
    }

    private static DescribedPredicate<JavaCall<?>> usesProviderModel(String model) {
        return new DescribedPredicate<>("a model of a provider is used") {

            @Override
            public boolean test(JavaCall<?> javaCall) {
                JavaClass targetOwner = javaCall.getTargetOwner();
                JavaCodeUnit origin = javaCall.getOrigin();

                JavaClass originOwner = origin.getOwner();
                String targetName = targetOwner.getFullName();
                String targetPackageName = targetOwner.getPackageName();

                return targetPackageName.startsWith("org.springframework.ai.") && !targetName.equals(model) &&
                    targetOwner.isAssignableTo(model) && !targetOwner.equals(originOwner);
            }
        };
    }

    private static ArchRule createRule(
        DescribedPredicate<JavaMethodCall> createsComponentModel, String model, String... excludedPackages) {

        return noClasses().that()
            .resideInAPackage("com.bytechef..")
            .and()
            .resideOutsideOfPackages(excludedPackages)
            .should()
            .callMethodWhere(createsComponentModel)
            .orShould()
            .callCodeUnitWhere(usesProviderModel(model));
    }

    private static boolean hasViolation(ArchRule archRule, String packageIdentifier) {
        JavaClasses javaClasses = ServerClasses.getJavaClasses();

        EvaluationResult evaluationResult = archRule.evaluate(
            javaClasses.that(JavaClass.Predicates.resideInAPackage(packageIdentifier)));

        return evaluationResult.hasViolation();
    }
}

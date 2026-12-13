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

package com.bytechef.cli.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.ResourceHints;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.util.ClassUtils;

/**
 * @author Ivica Cardic
 */
public class CliRuntimeHints implements RuntimeHintsRegistrar {

    static final List<String> CLIENT_MODEL_PACKAGES = List.of(
        "com.bytechef.cli.client.automation.model",
        "com.bytechef.cli.client.automationapiplatform.model",
        "com.bytechef.cli.client.automationapp.model",
        "com.bytechef.cli.client.automationdatatable.model",
        "com.bytechef.cli.client.embeddedconfiguration.model",
        "com.bytechef.cli.client.embeddedexecution.model",
        "com.bytechef.cli.client.platformcustomcomponent.model");

    static final String SKELETON_RESOURCES = "skeleton/**";

    private static final String COMMAND_PACKAGE = "com.bytechef.cli.command";

    private final BindingReflectionHintsRegistrar bindingReflectionHintsRegistrar =
        new BindingReflectionHintsRegistrar();

    @Override
    public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
        ClassPathScanningCandidateComponentProvider scanner = new IndependentClassScanner();

        scanner.setResourceLoader(new DefaultResourceLoader(classLoader));

        for (String clientModelPackage : CLIENT_MODEL_PACKAGES) {
            bindingReflectionHintsRegistrar.registerReflectionHints(
                hints.reflection(), findClasses(scanner, clientModelPackage, classLoader));
        }

        Class<?>[] commandRecords = Arrays.stream(findClasses(scanner, COMMAND_PACKAGE, classLoader))
            .filter(Class::isRecord)
            .toArray(Class<?>[]::new);

        bindingReflectionHintsRegistrar.registerReflectionHints(hints.reflection(), commandRecords);

        ResourceHints resourceHints = hints.resources();

        resourceHints.registerPattern(SKELETON_RESOURCES);
    }

    private static Class<?>[] findClasses(
        ClassPathScanningCandidateComponentProvider scanner, String basePackage, ClassLoader classLoader) {

        List<Class<?>> classes = new ArrayList<>();

        for (BeanDefinition beanDefinition : scanner.findCandidateComponents(basePackage)) {
            String className = beanDefinition.getBeanClassName();

            if (className != null) {
                classes.add(ClassUtils.resolveClassName(className, classLoader));
            }
        }

        if (classes.isEmpty()) {
            throw new IllegalStateException("No classes found in " + basePackage);
        }

        return classes.toArray(Class<?>[]::new);
    }

    private static final class IndependentClassScanner extends ClassPathScanningCandidateComponentProvider {

        private IndependentClassScanner() {
            super(false);

            addIncludeFilter((metadataReader, metadataReaderFactory) -> true);
        }

        @Override
        protected boolean isCandidateComponent(AnnotatedBeanDefinition beanDefinition) {
            AnnotationMetadata metadata = beanDefinition.getMetadata();

            return metadata.isIndependent();
        }
    }
}

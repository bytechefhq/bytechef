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

package com.bytechef.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.LazyInitializationExcludeFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;

/**
 * @author Ivica Cardic
 */
@Configuration
class LazyInitializationConfiguration {

    private static final String BASE_PACKAGE = "com.bytechef.";

    @Bean
    static LazyInitializationExcludeFilter startupWorkLazyInitializationExcludeFilter() {
        return (beanName, beanDefinition, beanType) -> isStartupWorkBean(beanType);
    }

    private static boolean hasPostConstructMethod(Class<?> beanClass) {
        return !MethodIntrospector
            .selectMethods(
                beanClass,
                (MethodIntrospector.MetadataLookup<Boolean>) method -> AnnotatedElementUtils.hasAnnotation(
                    method, PostConstruct.class) ? Boolean.TRUE : null)
            .isEmpty();
    }

    private static boolean isStartupWorkBean(Class<?> beanType) {
        Class<?> beanClass = ClassUtils.getUserClass(beanType);

        String beanClassName = beanClass.getName();

        if (!beanClassName.startsWith(BASE_PACKAGE)) {
            return false;
        }

        return InitializingBean.class.isAssignableFrom(beanClass) || hasPostConstructMethod(beanClass);
    }
}

/*
 * Copyright 2016-2020 the original author or authors.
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
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.evaluator;

import java.util.List;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.expression.AccessException;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.MethodExecutor;
import org.springframework.expression.TypedValue;

/**
 * @author Arik Cohen
 * @since Mar, 06 2020
 */
class Config implements MethodExecutor {

    private static final String ALLOWED_PREFIXES_PROPERTY = "bytechef.workflow.config.allowed-prefixes";

    private final transient Environment environment;

    public Config(Environment environment) {
        this.environment = environment;
    }

    @Override
    public TypedValue execute(EvaluationContext context, Object target, Object... arguments) throws AccessException {
        String propertyName = (String) arguments[0];

        if (propertyName == null || !isAllowed(propertyName)) {
            throw new IllegalArgumentException(
                "config('" + propertyName + "') is not allowed. An administrator can allow it with the " +
                    ALLOWED_PREFIXES_PROPERTY + " property");
        }

        String value = environment.getProperty(propertyName);

        if (value == null) {
            throw new IllegalArgumentException("config('" + propertyName + "') is not set");
        }

        return new TypedValue(value);
    }

    private List<String> getAllowedPrefixes() {
        if (!(environment instanceof ConfigurableEnvironment)) {
            return List.of();
        }

        Binder binder = Binder.get(environment);

        return binder.bind(ALLOWED_PREFIXES_PROPERTY, Bindable.listOf(String.class))
            .orElse(List.of());
    }

    private boolean isAllowed(String propertyName) {
        for (String allowedPrefix : getAllowedPrefixes()) {
            String trimmedAllowedPrefix = allowedPrefix.trim();

            if (!trimmedAllowedPrefix.isEmpty() && propertyName.startsWith(trimmedAllowedPrefix)) {
                return true;
            }
        }

        return false;
    }
}

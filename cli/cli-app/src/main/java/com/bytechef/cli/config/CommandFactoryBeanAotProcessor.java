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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.springframework.aot.generate.GenerationContext;
import org.springframework.beans.factory.aot.BeanRegistrationAotContribution;
import org.springframework.beans.factory.aot.BeanRegistrationAotProcessor;
import org.springframework.beans.factory.aot.BeanRegistrationCode;
import org.springframework.beans.factory.aot.BeanRegistrationCodeFragments;
import org.springframework.beans.factory.aot.BeanRegistrationCodeFragmentsDecorator;
import org.springframework.beans.factory.config.ConstructorArgumentValues;
import org.springframework.beans.factory.config.ConstructorArgumentValues.ValueHolder;
import org.springframework.beans.factory.support.InstanceSupplier;
import org.springframework.beans.factory.support.RegisteredBean;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.javapoet.CodeBlock;
import org.springframework.shell.core.command.annotation.support.CommandFactoryBean;
import org.springframework.util.ReflectionUtils;

/**
 * @author Ivica Cardic
 */
class CommandFactoryBeanAotProcessor implements BeanRegistrationAotProcessor {

    @Override
    public BeanRegistrationAotContribution processAheadOfTime(RegisteredBean registeredBean) {
        if (!CommandFactoryBean.class.equals(registeredBean.getBeanClass())) {
            return null;
        }

        RootBeanDefinition beanDefinition = registeredBean.getMergedBeanDefinition();
        ConstructorArgumentValues constructorArgumentValues = beanDefinition.getConstructorArgumentValues();

        ValueHolder valueHolder = constructorArgumentValues.getIndexedArgumentValue(0, null);

        if (constructorArgumentValues.getArgumentCount() != 1 || valueHolder == null
            || !(valueHolder.getValue() instanceof Method method)) {

            throw new IllegalStateException(
                "Spring Shell's " + CommandFactoryBean.class.getName() + " bean '" + registeredBean.getBeanName()
                    + "' was expected to have one constructor argument, a " + Method.class.getName()
                    + " at index 0, but has " + describe(constructorArgumentValues, valueHolder)
                    + "; update CommandFactoryBeanAotProcessor to the Spring Shell version in use");
        }

        return BeanRegistrationAotContribution.withCustomCodeFragments(
            codeFragments -> new CommandFactoryBeanCodeFragments(codeFragments, method));
    }

    private static String describe(ConstructorArgumentValues constructorArgumentValues, ValueHolder valueHolder) {
        int argumentCount = constructorArgumentValues.getArgumentCount();

        if (argumentCount == 0) {
            return "no constructor arguments";
        }

        Object value = valueHolder == null ? null : valueHolder.getValue();

        if (value == null) {
            return argumentCount + " constructor argument(s), with no value at index 0";
        }

        Class<?> valueClass = value.getClass();

        return argumentCount + " constructor argument(s), with " + valueClass.getName() + " at index 0";
    }

    private static final class CommandFactoryBeanCodeFragments extends BeanRegistrationCodeFragmentsDecorator {

        private final Method method;

        private CommandFactoryBeanCodeFragments(BeanRegistrationCodeFragments delegate, Method method) {
            super(delegate);

            this.method = method;
        }

        @Override
        public CodeBlock generateSetBeanDefinitionPropertiesCode(
            GenerationContext generationContext, BeanRegistrationCode beanRegistrationCode,
            RootBeanDefinition beanDefinition, Predicate<String> attributeFilter) {

            RootBeanDefinition beanDefinitionWithoutMethod = new RootBeanDefinition(beanDefinition);

            ConstructorArgumentValues constructorArgumentValues =
                beanDefinitionWithoutMethod.getConstructorArgumentValues();

            constructorArgumentValues.clear();

            return super.generateSetBeanDefinitionPropertiesCode(
                generationContext, beanRegistrationCode, beanDefinitionWithoutMethod, attributeFilter);
        }

        @Override
        public CodeBlock generateInstanceSupplierCode(
            GenerationContext generationContext, BeanRegistrationCode beanRegistrationCode,
            boolean allowDirectSupplierShortcut) {

            List<CodeBlock> parameterTypeCodeBlocks = new ArrayList<>();

            for (Class<?> parameterType : method.getParameterTypes()) {
                parameterTypeCodeBlocks.add(CodeBlock.of("$T.class", parameterType));
            }

            CodeBlock parameterTypesCodeBlock = parameterTypeCodeBlocks.isEmpty()
                ? CodeBlock.of("")
                : CodeBlock.of(", $L", CodeBlock.join(parameterTypeCodeBlocks, ", "));

            return CodeBlock.of(
                "$T.using(() -> new $T($T.findMethod($T.class, $S$L)))", InstanceSupplier.class,
                CommandFactoryBean.class, ReflectionUtils.class, method.getDeclaringClass(), method.getName(),
                parameterTypesCodeBlock);
        }
    }
}

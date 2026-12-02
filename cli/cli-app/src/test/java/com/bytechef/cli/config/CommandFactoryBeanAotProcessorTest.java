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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aot.generate.GenerationContext;
import org.springframework.beans.factory.aot.BeanRegistrationAotContribution;
import org.springframework.beans.factory.aot.BeanRegistrationCode;
import org.springframework.beans.factory.aot.BeanRegistrationCodeFragments;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RegisteredBean;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.javapoet.CodeBlock;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.EnableCommand;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.shell.core.command.annotation.support.CommandFactoryBean;
import org.springframework.shell.core.command.annotation.support.EnableCommandRegistrar;

/**
 * @author Ivica Cardic
 */
class CommandFactoryBeanAotProcessorTest {

    private final CommandFactoryBeanAotProcessor commandFactoryBeanAotProcessor = new CommandFactoryBeanAotProcessor();
    private final GenerationContext generationContext = mock(GenerationContext.class);
    private final BeanRegistrationCode beanRegistrationCode = mock(BeanRegistrationCode.class);

    @Test
    void testGeneratesALookupOfTheCommandMethodThatEnableCommandRegisters() {
        DefaultListableBeanFactory beanFactory = registerSampleCommand();

        BeanRegistrationAotContribution contribution = commandFactoryBeanAotProcessor.processAheadOfTime(
            RegisteredBean.of(beanFactory, "sample"));

        assertNotNull(contribution);

        BeanRegistrationCodeFragments codeFragments = contribution.customizeBeanRegistrationCodeFragments(
            generationContext, mock(BeanRegistrationCodeFragments.class));

        CodeBlock instanceSupplierCode = codeFragments.generateInstanceSupplierCode(
            generationContext, beanRegistrationCode, false);

        assertEquals(
            "org.springframework.beans.factory.support.InstanceSupplier.using(() -> new "
                + "org.springframework.shell.core.command.annotation.support.CommandFactoryBean("
                + "org.springframework.util.ReflectionUtils.findMethod("
                + "com.bytechef.cli.config.CommandFactoryBeanAotProcessorTest.SampleCommand.class, \"sample\", "
                + "java.lang.String.class, boolean.class, int.class)))",
            instanceSupplierCode.toString());
    }

    @Test
    void testLeavesTheMethodOutOfTheGeneratedBeanDefinitionProperties() {
        DefaultListableBeanFactory beanFactory = registerSampleCommand();
        BeanRegistrationCodeFragments delegateCodeFragments = mock(BeanRegistrationCodeFragments.class);

        BeanRegistrationAotContribution contribution = commandFactoryBeanAotProcessor.processAheadOfTime(
            RegisteredBean.of(beanFactory, "sample"));

        assertNotNull(contribution);

        BeanRegistrationCodeFragments codeFragments = contribution.customizeBeanRegistrationCodeFragments(
            generationContext, delegateCodeFragments);
        RootBeanDefinition beanDefinition = (RootBeanDefinition) beanFactory.getMergedBeanDefinition("sample");

        codeFragments.generateSetBeanDefinitionPropertiesCode(
            generationContext, beanRegistrationCode, beanDefinition, attribute -> true);

        ArgumentCaptor<RootBeanDefinition> beanDefinitionCaptor = ArgumentCaptor.forClass(RootBeanDefinition.class);

        verify(delegateCodeFragments).generateSetBeanDefinitionPropertiesCode(
            any(), any(), beanDefinitionCaptor.capture(), any());

        RootBeanDefinition generatedBeanDefinition = beanDefinitionCaptor.getValue();

        assertTrue(generatedBeanDefinition.getConstructorArgumentValues()
            .isEmpty());
        assertEquals(CommandFactoryBean.class, generatedBeanDefinition.getBeanClass());
    }

    @Test
    void testIgnoresOtherBeans() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        beanFactory.registerBeanDefinition("sampleCommand", new RootBeanDefinition(SampleCommand.class));

        assertNull(commandFactoryBeanAotProcessor.processAheadOfTime(RegisteredBean.of(beanFactory, "sampleCommand")));
    }

    @Test
    void testRejectsACommandFactoryBeanWhoseFirstConstructorArgumentIsNotAMethod() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        beanFactory.registerBeanDefinition(
            "sample", BeanDefinitionBuilder.genericBeanDefinition(CommandFactoryBean.class)
                .addConstructorArgValue("sample")
                .getBeanDefinition());

        RegisteredBean registeredBean = RegisteredBean.of(beanFactory, "sample");

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> commandFactoryBeanAotProcessor.processAheadOfTime(registeredBean));

        assertTrue(exception.getMessage()
            .contains(CommandFactoryBean.class.getName()), exception.getMessage());
        assertTrue(exception.getMessage()
            .contains("java.lang.String"), exception.getMessage());
    }

    @Test
    void testRejectsACommandFactoryBeanWithoutConstructorArguments() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        beanFactory.registerBeanDefinition("sample", new RootBeanDefinition(CommandFactoryBean.class));

        RegisteredBean registeredBean = RegisteredBean.of(beanFactory, "sample");

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> commandFactoryBeanAotProcessor.processAheadOfTime(registeredBean));

        assertTrue(exception.getMessage()
            .contains(CommandFactoryBean.class.getName()), exception.getMessage());
    }

    private static DefaultListableBeanFactory registerSampleCommand() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        EnableCommandRegistrar enableCommandRegistrar = new EnableCommandRegistrar();

        enableCommandRegistrar.setEnvironment(new StandardEnvironment());

        enableCommandRegistrar.registerBeanDefinitions(
            AnnotationMetadata.introspect(SampleConfiguration.class), beanFactory);

        return beanFactory;
    }

    @EnableCommand(SampleCommand.class)
    static class SampleConfiguration {
    }

    static class SampleCommand {

        @Command(name = "sample")
        public void sample(
            @Option(longName = "name") String name, @Option(longName = "flag") boolean flag,
            @Option(longName = "count") int count) {

            throw new UnsupportedOperationException();
        }
    }
}

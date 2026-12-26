package org.openapitools.configuration;

import java.math.BigDecimal;
import java.net.URI;
import java.util.UUID;

import com.bytechef.ee.automation.configuration.public_.web.rest.model.ConnectionAuthorizationTypeModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowExecutionStatusModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowKindModel;

import jakarta.annotation.Generated;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;

/**
 * This class provides Spring Converter beans for the enum models in the OpenAPI specification.
 *
 * By default, Spring only converts primitive types to enums using Enum::valueOf, which can prevent
 * correct conversion if the OpenAPI specification is using an `enumPropertyNaming` other than
 * `original` or the specification has an integer enum.
 */
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
@Configuration(value = "org.openapitools.configuration.enumConverterConfiguration")
public class EnumConverterConfiguration {

    @Bean(name = "org.openapitools.configuration.EnumConverterConfiguration.connectionAuthorizationTypeConverter")
    Converter<String, ConnectionAuthorizationTypeModel> connectionAuthorizationTypeConverter() {
        return new Converter<String, ConnectionAuthorizationTypeModel>() {
            @Override
            public ConnectionAuthorizationTypeModel convert(String source) {
                return ConnectionAuthorizationTypeModel.fromValue(source);
            }
        };
    }
    @Bean(name = "org.openapitools.configuration.EnumConverterConfiguration.environmentConverter")
    Converter<String, EnvironmentModel> environmentConverter() {
        return new Converter<String, EnvironmentModel>() {
            @Override
            public EnvironmentModel convert(String source) {
                return EnvironmentModel.fromValue(source);
            }
        };
    }
    @Bean(name = "org.openapitools.configuration.EnumConverterConfiguration.workflowExecutionStatusConverter")
    Converter<String, WorkflowExecutionStatusModel> workflowExecutionStatusConverter() {
        return new Converter<String, WorkflowExecutionStatusModel>() {
            @Override
            public WorkflowExecutionStatusModel convert(String source) {
                return WorkflowExecutionStatusModel.fromValue(source);
            }
        };
    }
    @Bean(name = "org.openapitools.configuration.EnumConverterConfiguration.workflowKindConverter")
    Converter<String, WorkflowKindModel> workflowKindConverter() {
        return new Converter<String, WorkflowKindModel>() {
            @Override
            public WorkflowKindModel convert(String source) {
                return WorkflowKindModel.fromValue(source);
            }
        };
    }

}

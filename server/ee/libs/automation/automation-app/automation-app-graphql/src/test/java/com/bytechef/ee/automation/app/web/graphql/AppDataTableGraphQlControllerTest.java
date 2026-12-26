/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDataTableFacade;
import com.bytechef.exception.ConfigurationException;
import java.lang.reflect.Method;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 */
class AppDataTableGraphQlControllerTest {

    private static final long APP_INSTANCE_ID = 50L;

    private AppDataTableFacade appDataTableFacade;
    private AppDataTableGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        appDataTableFacade = mock(AppDataTableFacade.class);

        controller = new AppDataTableGraphQlController(appDataTableFacade);
    }

    @Test
    void testControllerOwnsNoAuthorization() {
        for (Method method : AppDataTableGraphQlController.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).isNull();
        }
    }

    @Test
    void testAppDataTablesDelegates() {
        when(appDataTableFacade.getBindings(APP_INSTANCE_ID)).thenReturn(List.of(bindingDto()));

        assertThat(controller.appDataTables(APP_INSTANCE_ID)).containsExactly(
            new AppDataTableGraphQlController.AppDataTableBindingResponse(
                "requests", 7L, List.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), "requester",
                List.of("title"),
                List.of(
                    new AppDataTableGraphQlController.AppServerSetValueResponse(
                        "status", AppServerSetValueType.CONSTANT, "Waiting"))));
    }

    @Test
    void testBindAppDataTableDelegates() {
        when(appDataTableFacade.bind(APP_INSTANCE_ID, bindingDto())).thenReturn(bindingDto());

        AppDataTableGraphQlController.AppDataTableBindingResponse response = controller.bindAppDataTable(
            APP_INSTANCE_ID,
            new AppDataTableGraphQlController.AppDataTableBindingInput(
                "requests", 7L, List.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ), "requester",
                List.of("title"),
                List.of(
                    new AppDataTableGraphQlController.AppServerSetValueInput(
                        "status", AppServerSetValueType.CONSTANT, "Waiting"))));

        assertThat(response.key()).isEqualTo("requests");
        assertThat(response.operations()).containsExactly(AppDataTableOperation.READ, AppDataTableOperation.CREATE);
    }

    @Test
    void testBindAppDataTableRefusesAColumnWithTwoServerSetValues() {
        assertThatThrownBy(
            () -> controller.bindAppDataTable(
                APP_INSTANCE_ID,
                new AppDataTableGraphQlController.AppDataTableBindingInput(
                    "requests", 7L, List.of(AppDataTableOperation.CREATE), null, List.of(),
                    List.of(
                        new AppDataTableGraphQlController.AppServerSetValueInput(
                            "status", AppServerSetValueType.CONSTANT, "Waiting"),
                        new AppDataTableGraphQlController.AppServerSetValueInput(
                            "status", AppServerSetValueType.CONSTANT, "Approved")))))
                                .isInstanceOf(ConfigurationException.class)
                                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                                .isEqualTo(AppErrorType.APP_DATA_TABLE_BINDING_INVALID.getErrorKey());

        verifyNoInteractions(appDataTableFacade);
    }

    @Test
    void testUnbindAppDataTableDelegates() {
        assertThat(controller.unbindAppDataTable(APP_INSTANCE_ID, "requests")).isTrue();

        verify(appDataTableFacade).unbind(APP_INSTANCE_ID, "requests");
    }

    private static AppDataTableBindingDTO bindingDto() {
        return new AppDataTableBindingDTO(
            "requests", 7L, EnumSet.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), "requester",
            List.of("title"), Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting")));
    }
}

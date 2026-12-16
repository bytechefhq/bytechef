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

package com.bytechef.platform.component.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.tool.ComponentTools.ActionMinimalInfo;
import com.bytechef.platform.component.tool.ComponentTools.TriggerMinimalInfo;
import com.bytechef.platform.component.tool.TaskTools.TaskMinimalInfo;
import com.bytechef.platform.component.tool.TaskTools.TaskValidationResult;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools.TaskDispatcherMinimalInfo;
import com.bytechef.platform.workflow.validator.WorkflowTaskValidatorImpl;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Marko Kriskovic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class TaskToolsTest {

    @Mock
    private ComponentTools componentTools;

    @Mock
    private TaskDispatcherTools taskDispatcherTools;

    private TaskTools taskTools;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        taskTools = new TaskTools(componentTools, taskDispatcherTools, new WorkflowTaskValidatorImpl());
    }

    @Test
    void testValidateTaskEnforcesScheduleDayOfWeekOptions() {
        ArrayProperty dayOfWeekProperty = new ArrayProperty(
            ComponentDsl.array("dayOfWeek")
                .items(ComponentDsl.integer())
                .options(
                    List.of(
                        ComponentDsl.option("Sunday", 1), ComponentDsl.option("Monday", 2),
                        ComponentDsl.option("Tuesday", 3), ComponentDsl.option("Wednesday", 4),
                        ComponentDsl.option("Thursday", 5), ComponentDsl.option("Friday", 6),
                        ComponentDsl.option("Saturday", 7)))
                .required(true));

        when(componentTools.getProperties(eq("schedule"), eq("everyDay"), eq(1), isNull()))
            .thenReturn(List.of(ToolUtils.convertToPropertyInfo(dayOfWeekProperty)));

        TaskValidationResult invalidResult = taskTools.validateTask(
            scheduleTask("[0, 1, 2, 3, 4, 5, 6]"), "trigger", "everyDay", "schedule", 1, null);

        assertThat(invalidResult.valid()).isFalse();
        assertThat(invalidResult.errors()).contains("dayOfWeek[0]");

        TaskValidationResult validResult = taskTools.validateTask(
            scheduleTask("[1, 2, 3, 4, 5, 6, 7]"), "trigger", "everyDay", "schedule", 1, null);

        assertThat(validResult.valid()).isTrue();
    }

    @Test
    void getTaskOutputPropertyNoErrors() {
        taskTools.getTaskOutputProperty("trigger", "trigger", "component", 1, null);
    }

    @Test
    void getTaskOutputPropertyWithTriggerType() {
        PropertyInfo mockPropertyInfo = new PropertyInfo(
            "output", "object", "Output description", false, false, null, null);

        when(componentTools.getOutputProperty(eq("component"), eq("trigger"), eq(1), isNull()))
            .thenReturn(mockPropertyInfo);

        PropertyInfo result = taskTools.getTaskOutputProperty("trigger", "trigger", "component", 1, null);

        assertNotNull(result);
        verify(componentTools).getOutputProperty("component", "trigger", 1, null);
    }

    @Test
    void getTaskOutputPropertyWithActionType() {
        PropertyInfo mockPropertyInfo = new PropertyInfo(
            "output", "object", "Output description", false, false, null, null);

        when(componentTools.getOutputProperty(eq("component"), eq("action"), eq(1), isNull()))
            .thenReturn(mockPropertyInfo);

        PropertyInfo result = taskTools.getTaskOutputProperty("action", "action", "component", 1, null);

        assertNotNull(result);
        verify(componentTools).getOutputProperty("component", "action", 1, null);
    }

    @Test
    void getTaskOutputPropertyWithTaskDispatcherType() {
        PropertyInfo mockPropertyInfo = new PropertyInfo(
            "output", "object", "Output description", false, false, null, null);

        when(taskDispatcherTools.getTaskDispatcherOutput(eq("dispatcher"), eq(1)))
            .thenReturn(mockPropertyInfo);

        PropertyInfo result = taskTools.getTaskOutputProperty("taskDispatcher", "dispatcher", "dispatcher", 1, null);

        assertNotNull(result);
        verify(taskDispatcherTools).getTaskDispatcherOutput("dispatcher", 1);
    }

    @Test
    void getTaskOutputPropertyWithException() {
        when(componentTools.getOutputProperty(eq("component"), eq("action"), eq(1), isNull()))
            .thenThrow(new RuntimeException("Task not found"));

        assertThrows(
            RuntimeException.class,
            () -> taskTools.getTaskOutputProperty("action", "action", "component", 1, null));
    }

    @Test
    void getTaskOutputPropertyWithDifferentVersion() {
        PropertyInfo mockPropertyInfo = new PropertyInfo(
            "output", "object", "Output description", false, false, null, null);

        when(componentTools.getOutputProperty(eq("myComponent"), eq("customAction"), eq(5), isNull()))
            .thenReturn(mockPropertyInfo);

        PropertyInfo result = taskTools.getTaskOutputProperty("action", "customAction", "myComponent", 5, null);

        assertNotNull(result);
        verify(componentTools).getOutputProperty("myComponent", "customAction", 5, null);
    }

    @Test
    void testListTasksFiltersDisallowedComponentsButKeepsTaskDispatchers() {
        when(componentTools.listActions(any())).thenReturn(List.of(
            new ActionMinimalInfo("sendMessage", "Send a message", "slack"),
            new ActionMinimalInfo("createRow", "Create a row", "googleSheets")));
        when(componentTools.listTriggers(any())).thenReturn(List.of(
            new TriggerMinimalInfo("newMessage", "New message", "slack")));
        when(taskDispatcherTools.listTaskDispatchers()).thenReturn(List.of(
            new TaskDispatcherMinimalInfo("condition", "Branch on a condition", 1)));

        ToolContext toolContext = new ToolContext(Map.of(
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of("slack")));

        List<TaskMinimalInfo> result = taskTools.listTasks(null, null, toolContext);

        assertThat(result)
            .extracting(TaskMinimalInfo::componentName)
            .containsExactlyInAnyOrder("slack", "slack", null);
    }

    @Test
    void testListTasksWithoutToolContextReturnsEverything() {
        when(componentTools.listActions(any())).thenReturn(List.of(
            new ActionMinimalInfo("sendMessage", "Send a message", "slack"),
            new ActionMinimalInfo("createRow", "Create a row", "googleSheets")));
        when(componentTools.listTriggers(any())).thenReturn(List.of());
        when(taskDispatcherTools.listTaskDispatchers()).thenReturn(List.of());

        List<TaskMinimalInfo> result = taskTools.listTasks(null, null, null);

        assertThat(result)
            .extracting(TaskMinimalInfo::componentName)
            .containsExactlyInAnyOrder("slack", "googleSheets");
    }

    @Test
    void testSearchTasksFiltersDisallowedComponentsButKeepsTaskDispatchers() {
        when(componentTools.searchActions(eq("row"), any())).thenReturn(List.of(
            new ActionMinimalInfo("createRow", "Create a row", "googleSheets"),
            new ActionMinimalInfo("addRow", "Add a row", "airtable")));
        when(componentTools.searchTriggers(eq("row"), any())).thenReturn(List.of());
        when(taskDispatcherTools.searchTaskDispatchers("row")).thenReturn(List.of(
            new TaskDispatcherMinimalInfo("loop", "Loop over rows", 1)));

        ToolContext toolContext = new ToolContext(Map.of(
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of("googleSheets")));

        List<TaskMinimalInfo> result = taskTools.searchTasks("row", null, null, toolContext);

        assertThat(result)
            .extracting(TaskMinimalInfo::componentName)
            .containsExactlyInAnyOrder("googleSheets", null);
    }

    @Test
    void testListTasksAppliesAllowListFilterBeforeLimit() {
        when(componentTools.listActions(any())).thenReturn(List.of(
            new ActionMinimalInfo("createRow", "Create a row", "googleSheets"),
            new ActionMinimalInfo("addRow", "Add a row", "googleSheets"),
            new ActionMinimalInfo("sendMessage", "Send a message", "slack"),
            new ActionMinimalInfo("updateMessage", "Update a message", "slack")));
        when(componentTools.listTriggers(any())).thenReturn(List.of());
        when(taskDispatcherTools.listTaskDispatchers()).thenReturn(List.of());

        ToolContext toolContext = new ToolContext(Map.of(
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of("slack")));

        // The two disallowed googleSheets actions come first; a limit-first implementation would
        // truncate to them and then filter to an empty list. Filtering before the limit keeps both slack actions.
        List<TaskMinimalInfo> result = taskTools.listTasks(null, 2, toolContext);

        assertThat(result)
            .extracting(TaskMinimalInfo::componentName)
            .containsExactly("slack", "slack");
    }

    @Test
    void testListTasksWithEmptyAllowListReturnsEverything() {
        when(componentTools.listActions(any())).thenReturn(List.of(
            new ActionMinimalInfo("sendMessage", "Send a message", "slack"),
            new ActionMinimalInfo("createRow", "Create a row", "googleSheets")));
        when(componentTools.listTriggers(any())).thenReturn(List.of());
        when(taskDispatcherTools.listTaskDispatchers()).thenReturn(List.of());

        ToolContext toolContext = new ToolContext(Map.of(
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of()));

        List<TaskMinimalInfo> result = taskTools.listTasks(null, null, toolContext);

        assertThat(result)
            .extracting(TaskMinimalInfo::componentName)
            .containsExactlyInAnyOrder("slack", "googleSheets");
    }

    @Test
    void testListTasksWithNonSetAllowListValueReturnsEverything() {
        when(componentTools.listActions(any())).thenReturn(List.of(
            new ActionMinimalInfo("sendMessage", "Send a message", "slack"),
            new ActionMinimalInfo("createRow", "Create a row", "googleSheets")));
        when(componentTools.listTriggers(any())).thenReturn(List.of());
        when(taskDispatcherTools.listTaskDispatchers()).thenReturn(List.of());

        ToolContext toolContext = new ToolContext(Map.of(
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, List.of("slack")));

        List<TaskMinimalInfo> result = taskTools.listTasks(null, null, toolContext);

        assertThat(result)
            .extracting(TaskMinimalInfo::componentName)
            .containsExactlyInAnyOrder("slack", "googleSheets");
    }

    @Test
    void testGetTaskRejectsAComponentOutsideTheAllowList() {
        ToolContext toolContext = new ToolContext(Map.of(
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of("slack")));

        ExecutionException executionException = assertThrows(
            ExecutionException.class,
            () -> taskTools.getTask("action", "createRecord", "salesforce", null, toolContext));

        assertThat(executionException.getMessage())
            .isEqualTo("This chat can't use salesforce: it isn't one of the integrations available to this user.");
        verify(componentTools, never()).getAction(anyString(), anyString(), any(), any());
    }

    @Test
    void testGetTaskDefinitionOfATaskDispatcherIgnoresTheAllowList() {
        when(taskDispatcherTools.getTaskDispatcherDefinition("condition", null)).thenReturn("{}");

        ToolContext toolContext = new ToolContext(Map.of(
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of("slack")));

        String result = taskTools.getTaskDefinition("taskDispatcher", "condition", null, null, toolContext);

        assertThat(result).isEqualTo("{}");
    }

    private static String scheduleTask(String dayOfWeek) {
        return "{\"label\": \"Every Day\", \"name\": \"trigger_1\", \"type\": \"schedule/v1/everyDay\", " +
            "\"parameters\": {\"dayOfWeek\": " + dayOfWeek + "}}";
    }
}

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

package com.bytechef.automation.datasync.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
class DataSyncFacadeAuthorizationTest {

    private static final String CREATE_BY_WORKSPACE =
        "hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_CREATE') and " +
            "(#projectId == null or hasPermission(#projectId, 'Project', 'WORKFLOW_CREATE'))";
    private static final String CREATE_INTO_TARGET_PROJECT =
        "hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_CREATE') and " +
            "hasPermission(#targetProjectId, 'Project', 'WORKFLOW_CREATE')";
    private static final String VIEW_BY_WORKSPACE = "hasPermission(#workspaceId, 'Workspace', 'DATA_SYNC_VIEW')";
    private static final String VIEW_BY_ID = "hasPermission(#id, 'DataSync', 'DATA_SYNC_VIEW')";
    private static final String EDIT_BY_ID = "hasPermission(#id, 'DataSync', 'DATA_SYNC_EDIT')";
    private static final String DELETE_BY_ID = "hasPermission(#id, 'DataSync', 'DATA_SYNC_DELETE')";
    private static final String PUBLISH_BY_PROJECT = "hasPermission(#projectId, 'Project', 'DATA_SYNC_PUBLISH')";
    private static final String VIEW_BY_PROJECT = "hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')";
    private static final String PROJECT_DELETE_BY_PROJECT =
        "hasPermission(#projectId, 'Project', 'PROJECT_DELETE')";
    private static final String ELEMENT_EDIT = "hasPermission(#elementId, 'DataSyncElement', 'DATA_SYNC_EDIT')";

    @Test
    void testEveryFacadeMethodIsGated() {
        List<String> ungated = Arrays.stream(DataSyncFacadeImpl.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()))
            .filter(method -> !method.isSynthetic())
            .filter(method -> {
                PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

                return preAuthorize == null || !preAuthorize.value()
                    .startsWith("hasPermission(");
            })
            .map(Method::getName)
            .toList();

        assertThat(ungated).isEmpty();
    }

    @Test
    void testPublishDataSyncIsGone() {
        assertThat(DataSyncFacade.class.getDeclaredMethods())
            .extracting(Method::getName)
            .doesNotContain("publishDataSync");
    }

    @Test
    void testFacadeMethodCountIsPinned() {
        assertThat(DataSyncFacade.class.getDeclaredMethods()).hasSize(18);

        assertThat(DataSyncFacade.class.getDeclaredMethods())
            .extracting(Method::getName)
            .containsExactlyInAnyOrder(
                "createDataSync", "updateDataSync", "deleteDataSync", "getDataSync", "getDataSyncs",
                "updateDataSyncTrigger", "setDataSyncElement", "updateDataSyncElement", "getDataSyncVersions",
                "getDataSyncDeployments", "runDataSyncDeployment", "prepareProjectPublish", "isProjectPublishable",
                "deleteProjectDataSyncs", "copyProjectDataSyncs", "exportDataSync", "importDataSync",
                "updateDataSyncFromExport");
    }

    @Test
    void testRunDataSyncDeploymentHasNoTransactional() throws NoSuchMethodException {
        Method method = DataSyncFacadeImpl.class.getMethod("runDataSyncDeployment", long.class, long.class);

        assertThat(method.getAnnotation(Transactional.class)).isNull();
    }

    @Test
    void testExpressions() throws NoSuchMethodException {
        assertExpression(CREATE_BY_WORKSPACE, "createDataSync", String.class, String.class, long.class, Long.class);
        assertExpression(EDIT_BY_ID, "updateDataSync", long.class, String.class, String.class);
        assertExpression(DELETE_BY_ID, "deleteDataSync", long.class);
        assertExpression(VIEW_BY_ID, "getDataSync", long.class);
        assertExpression(VIEW_BY_WORKSPACE, "getDataSyncs", long.class);
        assertExpression(EDIT_BY_ID, "updateDataSyncTrigger", long.class, TriggerType.class, Map.class);
        assertExpression(
            EDIT_BY_ID, "setDataSyncElement", long.class, Kind.class, String.class, int.class, String.class,
            Map.class, Long.class);
        assertExpression(ELEMENT_EDIT, "updateDataSyncElement", long.class, Map.class, Long.class);
        assertExpression(VIEW_BY_ID, "getDataSyncVersions", long.class);
        assertExpression(VIEW_BY_WORKSPACE, "getDataSyncDeployments", long.class);
        assertExpression(EDIT_BY_ID, "runDataSyncDeployment", long.class, long.class);
        assertExpression(PUBLISH_BY_PROJECT, "prepareProjectPublish", long.class);
        assertExpression(VIEW_BY_PROJECT, "isProjectPublishable", long.class);
        assertExpression(PROJECT_DELETE_BY_PROJECT, "deleteProjectDataSyncs", long.class);
        assertExpression(VIEW_BY_ID, "exportDataSync", long.class);
        assertExpression(CREATE_BY_WORKSPACE, "importDataSync", long.class, String.class, Long.class);
        assertExpression(CREATE_INTO_TARGET_PROJECT, "copyProjectDataSyncs", long.class, long.class, long.class);
        assertExpression(EDIT_BY_ID, "updateDataSyncFromExport", long.class, String.class);
    }

    private static void assertExpression(String expected, String methodName, Class<?>... parameterTypes)
        throws NoSuchMethodException {

        Method method = DataSyncFacadeImpl.class.getMethod(methodName, parameterTypes);

        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertThat(preAuthorize).as(methodName)
            .isNotNull();
        assertThat(preAuthorize.value()).as(methodName)
            .isEqualTo(expected);
    }
}

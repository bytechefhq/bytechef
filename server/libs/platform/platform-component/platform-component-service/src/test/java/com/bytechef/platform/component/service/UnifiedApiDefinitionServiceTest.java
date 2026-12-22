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

package com.bytechef.platform.component.service;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.unifiedApi;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.UnifiedApiDefinition.ModelType;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.definition.unified.base.adapter.ProviderModelAdapter;
import com.bytechef.component.definition.unified.base.mapper.ProviderModelMapper;
import com.bytechef.component.definition.unified.base.model.ProviderInputModel;
import com.bytechef.component.definition.unified.base.model.ProviderOutputModel;
import com.bytechef.component.definition.unified.base.model.UnifiedInputModel;
import com.bytechef.component.definition.unified.base.model.UnifiedOutputModel;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.UnifiedApiPage;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
public class UnifiedApiDefinitionServiceTest {

    private static final ComponentHandler ACCOUNTING_COMPONENT_HANDLER = () -> component("accountingTest")
        .title("Accounting Test")
        .actions(action("get").title("Get"))
        .unifiedApi(unifiedApi(UnifiedApiCategory.ACCOUNTING));

    private static final ComponentHandler CRM_COMPONENT_HANDLER = () -> component("crmTest")
        .title("CRM Test")
        .actions(action("get").title("Get"))
        .unifiedApi(unifiedApi(UnifiedApiCategory.CRM));

    private static final ComponentHandler PLAIN_COMPONENT_HANDLER = () -> component("plainTest")
        .title("Plain Test")
        .actions(action("get").title("Get"));

    private static final ComponentHandler TICKETING_COMPONENT_HANDLER = () -> component("ticketingTest")
        .title("Ticketing Test")
        .actions(action("get").title("Get"))
        .unifiedApi(unifiedApi(UnifiedApiCategory.TICKETING));

    private static final ComponentConnection COMPONENT_CONNECTION = new ComponentConnection(
        "providerTest", 1, 1L, Map.of("token", "secret"), null);

    private final Context context = mock(Context.class);
    private final ContextFactory contextFactory = mock(ContextFactory.class);
    private final ProviderInputModel providerInputModel = mock(ProviderInputModel.class);
    private final ProviderOutputModel providerOutputModel = mock(ProviderOutputModel.class);
    private final UnifiedInputModel unifiedInputModel = mock(UnifiedInputModel.class);
    private final UnifiedOutputModel unifiedOutputModel = mock(UnifiedOutputModel.class);

    @SuppressWarnings("unchecked")
    private final ProviderModelAdapter<ProviderInputModel, ProviderOutputModel> providerModelAdapter =
        mock(ProviderModelAdapter.class);

    @SuppressWarnings("unchecked")
    private final ProviderModelMapper<UnifiedInputModel, UnifiedOutputModel, ProviderInputModel, ProviderOutputModel> providerModelMapper =
        mock(ProviderModelMapper.class);

    @BeforeEach
    void beforeEach() {
        when(contextFactory.createContext("providerTest", COMPONENT_CONNECTION)).thenReturn(context);
        when(providerModelAdapter.getModelType()).thenReturn(TestModelType.ACCOUNT);
        when(providerModelMapper.desunify(unifiedInputModel, List.of())).thenReturn(providerInputModel);
        when(providerModelMapper.getModelType()).thenReturn(TestModelType.ACCOUNT);
        when(providerModelMapper.unify(providerOutputModel, List.of())).thenReturn(unifiedOutputModel);
    }

    @Test
    public void testExecuteCreateSendsTheMappedModelToTheProvider() {
        when(providerModelAdapter.create(same(providerInputModel), connectionParameters(), same(context)))
            .thenReturn("id1");

        String id = createUnifiedApiDefinitionService().executeCreate(
            UnifiedApiCategory.ATS, TestModelType.ACCOUNT, unifiedInputModel, COMPONENT_CONNECTION);

        Assertions.assertThat(id)
            .isEqualTo("id1");
    }

    @Test
    public void testExecuteDeleteDeletesTheProviderModel() {
        createUnifiedApiDefinitionService().executeDelete(
            UnifiedApiCategory.ATS, TestModelType.ACCOUNT, "id1", COMPONENT_CONNECTION);

        verify(providerModelAdapter).delete(eq("id1"), connectionParameters(), same(context));
    }

    @Test
    public void testExecuteGetReturnsTheUnifiedModel() {
        when(providerModelAdapter.get(eq("id1"), connectionParameters(), same(context)))
            .thenReturn(providerOutputModel);

        UnifiedOutputModel result = createUnifiedApiDefinitionService().executeGet(
            UnifiedApiCategory.ATS, TestModelType.ACCOUNT, "id1", COMPONENT_CONNECTION);

        Assertions.assertThat(result)
            .isSameAs(unifiedOutputModel);
    }

    @Test
    public void testExecuteGetPageReturnsTheUnifiedModelsAndTheNextCursor() {
        when(
            providerModelAdapter.getPage(
                connectionParameters(),
                argThat(parameters -> parameters != null && "2".equals(parameters.getString("page"))),
                same(context)))
                    .thenReturn(
                        new ProviderModelAdapter.Page<>(List.of(providerOutputModel), 1, Map.of("page", "3")));

        UnifiedApiPage unifiedApiPage = createUnifiedApiDefinitionService().executeGetPage(
            UnifiedApiCategory.ATS, TestModelType.ACCOUNT, Map.of("page", "2"), COMPONENT_CONNECTION);

        Assertions.assertThat(unifiedApiPage)
            .isEqualTo(new UnifiedApiPage(List.of(unifiedOutputModel), Map.of("page", "3")));
    }

    @Test
    public void testExecuteUpdateSendsTheMappedModelToTheProvider() {
        createUnifiedApiDefinitionService().executeUpdate(
            UnifiedApiCategory.ATS, TestModelType.ACCOUNT, "id1", unifiedInputModel, COMPONENT_CONNECTION);

        verify(providerModelAdapter).update(
            eq("id1"), same(providerInputModel), connectionParameters(), same(context));
    }

    @Test
    public void testGetUnifiedApiComponentDefinitionsReturnsOnlyRequestedCategory() {
        UnifiedApiDefinitionService unifiedApiDefinitionService = createUnifiedApiDefinitionService();

        List<ComponentDefinition> componentDefinitions =
            unifiedApiDefinitionService.getUnifiedApiComponentDefinitions(UnifiedApiCategory.CRM);

        Assertions.assertThat(componentDefinitions)
            .extracting(ComponentDefinition::getName)
            .containsExactly("crmTest");
    }

    @Test
    public void testGetUnifiedApiComponentDefinitionsReturnsEmptyForCategoryWithoutComponents() {
        UnifiedApiDefinitionService unifiedApiDefinitionService = createUnifiedApiDefinitionService();

        List<ComponentDefinition> componentDefinitions =
            unifiedApiDefinitionService.getUnifiedApiComponentDefinitions(UnifiedApiCategory.HRIS);

        Assertions.assertThat(componentDefinitions)
            .isEmpty();
    }

    private static Parameters connectionParameters() {
        return argThat(parameters -> parameters != null && "secret".equals(parameters.getString("token")));
    }

    private UnifiedApiDefinitionService createUnifiedApiDefinitionService() {
        ApplicationProperties applicationProperties = new ApplicationProperties();
        ApplicationProperties.Component component = new ApplicationProperties.Component();

        component.setRegistry(new ApplicationProperties.Component.Registry());
        applicationProperties.setComponent(component);

        ComponentHandler providerComponentHandler = () -> component("providerTest")
            .title("Provider Test")
            .actions(action("get").title("Get"))
            .unifiedApi(
                unifiedApi(UnifiedApiCategory.ATS)
                    .providerAdapters(providerModelAdapter)
                    .providerMappers(providerModelMapper));

        ComponentDefinitionRegistry componentDefinitionRegistry = new ComponentDefinitionRegistry(
            applicationProperties,
            List.of(
                ACCOUNTING_COMPONENT_HANDLER, CRM_COMPONENT_HANDLER, PLAIN_COMPONENT_HANDLER,
                TICKETING_COMPONENT_HANDLER, providerComponentHandler),
            List::of, List.of());

        return new UnifiedApiDefinitionServiceImpl(componentDefinitionRegistry, contextFactory);
    }

    private enum TestModelType implements ModelType {
        ACCOUNT
    }
}

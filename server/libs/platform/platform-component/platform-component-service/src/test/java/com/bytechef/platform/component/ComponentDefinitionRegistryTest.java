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

package com.bytechef.platform.component;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.UnifiedApiDefinition;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.slack.SlackComponentHandler;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.definition.ClusterRootComponentDefinition;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.handler.DynamicComponentHandlerRegistry;
import com.bytechef.platform.component.handler.loader.ComponentHandlerLoader.ComponentHandlerEntry;
import com.bytechef.platform.component.handler.loader.ComponentHandlerLoaderKind;
import com.bytechef.platform.component.index.ComponentIndex;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

public class ComponentDefinitionRegistryTest {

    private static final ClusterElementType REQUIRED_MODEL_TYPE = new ClusterElementType(
        "MODEL", "model", "Model", true);

    private static ComponentDefinitionRegistry createRegistry() {
        return createRegistry(new SlackComponentHandler());
    }

    private static ComponentDefinitionRegistry createRegistry(ComponentHandler componentHandler) {
        return createRegistry(componentHandler, List.of());
    }

    private static ComponentDefinitionRegistry createRegistry(
        ComponentHandler componentHandler, List<DynamicComponentHandlerRegistry> dynamicComponentHandlerRegistries) {

        ApplicationProperties applicationProperties = new ApplicationProperties();
        ApplicationProperties.Component component = new ApplicationProperties.Component();

        component.setRegistry(new ApplicationProperties.Component.Registry());
        applicationProperties.setComponent(component);

        return new ComponentDefinitionRegistry(
            applicationProperties,
            List.of(componentHandler),
            List::of,
            dynamicComponentHandlerRegistries);
    }

    private static ComponentDefinitionRegistry createClusterElementRegistry() {
        return createRegistry(
            () -> ComponentDsl.component("typedLookup")
                .title("Typed Lookup")
                .clusterElements(
                    ComponentDsl.<Object>clusterElement("chatModel")
                        .title("Chat Model")
                        .type(REQUIRED_MODEL_TYPE)
                        .object(Object::new)));
    }

    @Test
    public void testAnUnlistedDynamicComponentIsFoundByTheWorkflowsThatUseIt() {
        ComponentHandler petsComponentHandler = () -> ComponentDsl.component("pets")
            .title("Pets")
            .connection(ComponentDsl.connection());

        DynamicComponentHandlerRegistry dynamicComponentHandlerRegistry = new DynamicComponentHandlerRegistry() {

            @Override
            public List<? extends ComponentHandler> getComponentHandlers() {
                return List.of();
            }

            @Override
            public List<? extends ComponentHandler> getComponentHandlers(String componentName) {
                return Objects.equals(componentName, "pets") ? List.of(petsComponentHandler) : List.of();
            }

            @Override
            public Optional<ComponentHandler> fetchComponentHandler(String componentName, int componentVersion) {
                return Objects.equals(componentName, "pets") ? Optional.of(petsComponentHandler) : Optional.empty();
            }
        };

        ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(
            new SlackComponentHandler(), List.of(dynamicComponentHandlerRegistry));

        assertThat(componentDefinitionRegistry.getComponentDefinitions("pets")).isEmpty();
        assertThat(componentDefinitionRegistry.hasComponentDefinition("pets", 1)).isTrue();
        assertThat(componentDefinitionRegistry.hasComponentDefinition("cats", 1)).isFalse();
        assertThat(componentDefinitionRegistry.getConnectionDefinition("pets", 1)).isNotNull();
        assertThatThrownBy(() -> componentDefinitionRegistry.getConnectionDefinition("cats", 1))
            .isInstanceOf(NoSuchElementException.class)
            .hasMessageContaining("cats");
    }

    @Test
    public void testGetClusterElementDefinitionMatchesTheTypeByName() {
        ComponentDefinitionRegistry componentDefinitionRegistry = createClusterElementRegistry();

        ClusterElementDefinition<?> clusterElementDefinition = componentDefinitionRegistry.getClusterElementDefinition(
            "typedLookup", 1, "chatModel", new ClusterElementType("MODEL", "model", "Model", false));

        assertThat(clusterElementDefinition.getName())
            .isEqualTo("chatModel");
        assertThat(clusterElementDefinition.getType())
            .isEqualTo(REQUIRED_MODEL_TYPE);
    }

    @Test
    public void testGetClusterElementDefinitionExcludesATypeWithADifferentName() {
        ComponentDefinitionRegistry componentDefinitionRegistry = createClusterElementRegistry();

        ClusterElementType chatMemoryType = new ClusterElementType("CHAT_MEMORY", "model", "Model", true);

        assertThatThrownBy(
            () -> componentDefinitionRegistry.getClusterElementDefinition(
                "typedLookup", 1, "chatModel", chatMemoryType))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(
                        "The component 'typedLookup' does not contain the 'chatModel' cluster element with type " +
                            "'CHAT_MEMORY'.");
    }

    @Disabled
    @Test
    public void testGetActionDefinition() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetActionDefinitions() {
        // TODO
    }

    @Test
    public void testGetActionProperty() throws Exception {
        ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(
            () -> ComponentDsl.component("nestedLookup")
                .title("Nested Lookup")
                .actions(
                    ComponentDsl.action("find")
                        .title("Find")
                        .properties(
                            ComponentDsl.string("sortColumn"),
                            ComponentDsl.array("filters")
                                .items(
                                    ComponentDsl.object()
                                        .properties(ComponentDsl.string("field"))),
                            ComponentDsl.array("conditions")
                                .items(
                                    ComponentDsl.array()
                                        .items(
                                            ComponentDsl.object()
                                                .properties(
                                                    ComponentDsl.string("column"),
                                                    ComponentDsl.string("operation")))))
                        .perform((ActionDefinition.PerformFunction) (
                            inputParameters, connectionParameters, context) -> null)));

        assertThat(getActionProperty(componentDefinitionRegistry, "sortColumn").getName())
            .isEqualTo("sortColumn");
        assertThat(getActionProperty(componentDefinitionRegistry, "filters[0].field").getName())
            .isEqualTo("field");
        assertThat(getActionProperty(componentDefinitionRegistry, "conditions[0][1].column").getName())
            .isEqualTo("column");
        assertThat(getActionProperty(componentDefinitionRegistry, "conditions[1][0].operation").getName())
            .isEqualTo("operation");
    }

    @Disabled
    @Test
    public void testGetAuthorization() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetComponentConnectionDefinition() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetComponentDefinition() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetComponentDefinitions() {
        // TODO
    }

    @Test
    public void testGetComponentInputProperty() throws Exception {
        ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry();

        Property property = componentDefinitionRegistry.getComponentInputProperty(
            "slack", 1, "channel", "channel", ParametersFactory.create(Map.of()),
            ParametersFactory.create((ComponentConnection) null), Map.of(), Mockito.mock(ActionContext.class));

        assertThat(property.getName())
            .isEqualTo("channel");
        assertThat(property)
            .isInstanceOf(DynamicOptionsProperty.class);
    }

    @Disabled
    @Test
    public void testGetConnectionDefinition() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetConnectionDefinitions() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetTriggerDefinition() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetTriggerDefinitions() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetTriggerProperty() {
        // TODO
    }

    @Nested
    @ExtendWith(ObjectMapperSetupExtension.class)
    class IndexTest {

        @TempDir
        Path tempDir;

        private static ComponentDefinitionRegistry createRegistry(ComponentIndex componentIndex) {
            return createRegistry(componentIndex, List.of(), List::of);
        }

        private static ComponentDefinitionRegistry createRegistry(
            ComponentIndex componentIndex, List<String> excludeComponentNames,
            Supplier<List<ComponentHandlerEntry>> componentHandlerEntriesSupplier) {

            ApplicationProperties applicationProperties = new ApplicationProperties();
            ApplicationProperties.Component component = new ApplicationProperties.Component();

            ApplicationProperties.Component.Registry registry = new ApplicationProperties.Component.Registry();

            registry.setExclude(excludeComponentNames);

            component.setRegistry(registry);
            applicationProperties.setComponent(component);

            return new ComponentDefinitionRegistry(
                applicationProperties, List.of(), componentHandlerEntriesSupplier, List.of(),
                () -> Optional.of(componentIndex));
        }

        private static ComponentIndex createSlackIndex() {
            SlackComponentHandler slackComponentHandler = new SlackComponentHandler();

            ComponentDefinition slackComponentDefinition = slackComponentHandler.getDefinition();

            List<ComponentIndex.ItemSummary> actionSummaries = slackComponentDefinition.getActions()
                .stream()
                .map(actionDefinition -> new ComponentIndex.ItemSummary(
                    actionDefinition.getName(), actionDefinition.getTitle()
                        .orElse(null),
                    actionDefinition.getDescription()
                        .orElse(null)))
                .toList();

            return new ComponentIndex(
                List.of(
                    new ComponentIndex.Entry(
                        "slack", slackComponentDefinition.getVersion(), "Slack",
                        "Slack is a messaging platform for teams to communicate and collaborate.",
                        "path:assets/slack.svg", null, null,
                        new ComponentIndex.ConnectionSummary(1, true), actionSummaries, null, null,
                        null, null, List.of("channel"), null, SlackComponentHandler.class.getName(),
                        ComponentHandlerLoaderKind.DEFAULT)));
        }

        @Test
        public void testGetStaticComponentDefinitionsServesStubsFromIndex() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            List<ComponentDefinition> componentDefinitions =
                componentDefinitionRegistry.getStaticComponentDefinitions();

            assertThat(componentDefinitions)
                .extracting(ComponentDefinition::getName)
                .contains("slack", "manual", "missing");

            ComponentDefinition slackStub = componentDefinitions.stream()
                .filter(componentDefinition -> "slack".equals(componentDefinition.getName()))
                .findFirst()
                .orElseThrow();

            assertThat(slackStub.getTitle()).contains("Slack");
            assertThat(slackStub.getActions()).isNotEmpty();
            assertThat(slackStub.getConnection()).isPresent();

            assertThat(slackStub.getActions()
                .getFirst()
                .getProperties()).isEmpty();
        }

        @Test
        public void testGetComponentDefinitionLoadsFullComponentOnDemand() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition("slack", 1);

            assertThat(componentDefinition.getActions()
                .stream()
                .anyMatch(actionDefinition -> !actionDefinition.getProperties()
                    .isEmpty()))
                        .isTrue();

            assertThat(componentDefinition.getConnection()
                .orElseThrow()
                .getAuthorizations()).isNotEmpty();
        }

        @Test
        public void testGetComponentDefinitionsForUnknownNameReturnsEmpty() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            assertThat(componentDefinitionRegistry.getComponentDefinitions("nonexistent")).isEmpty();
        }

        @Test
        public void testGetComponentDefinitionsReturnsFullDefinitionsNotStubs() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            List<ComponentDefinition> componentDefinitions = componentDefinitionRegistry.getComponentDefinitions();

            assertThat(componentDefinitions)
                .extracting(ComponentDefinition::getName)
                .contains("slack", "manual", "missing");

            ComponentDefinition slackComponentDefinition = componentDefinitions.stream()
                .filter(componentDefinition -> "slack".equals(componentDefinition.getName()))
                .findFirst()
                .orElseThrow();

            assertThat(slackComponentDefinition.getActions()
                .stream()
                .anyMatch(actionDefinition -> !actionDefinition.getProperties()
                    .isEmpty()))
                        .isTrue();
        }

        @Test
        public void testFetchComponentDefinitionByVersionFromIndex() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            assertThat(componentDefinitionRegistry.fetchComponentDefinition("slack", 1)).isPresent();
            assertThat(componentDefinitionRegistry.fetchComponentDefinition("slack", 99)).isEmpty();
            assertThat(componentDefinitionRegistry.fetchComponentDefinition("slack", null)
                .orElseThrow()
                .getVersion()).isEqualTo(1);
        }

        @Test
        public void testHasComponentDefinitionFromIndex() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            assertThat(componentDefinitionRegistry.hasComponentDefinition("slack", 1)).isTrue();
            assertThat(componentDefinitionRegistry.hasComponentDefinition("slack", null)).isTrue();
            assertThat(componentDefinitionRegistry.hasComponentDefinition("nonexistent", null)).isFalse();
        }

        @Test
        public void testExcludedComponentIsHiddenFromIndexPaths() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(
                createSlackIndex(), List.of("slack"), List::of);

            assertThat(componentDefinitionRegistry.getStaticComponentDefinitions())
                .extracting(ComponentDefinition::getName)
                .doesNotContain("slack");

            assertThat(componentDefinitionRegistry.getComponentDefinitions("slack")).isEmpty();
        }

        @Test
        public void testExcludedComponentIsHiddenForAnyLetterCase() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(
                createSlackIndex(), List.of("slack"), List::of);

            assertThat(componentDefinitionRegistry.getComponentDefinitions("Slack")).isEmpty();
            assertThat(componentDefinitionRegistry.hasComponentDefinition("SLACK", 1)).isFalse();
            assertThat(componentDefinitionRegistry.fetchComponentDefinition("Slack", 1)).isEmpty();
        }

        @Test
        public void testExcludeListIgnoresLetterCase() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(
                createSlackIndex(), List.of("SLACK"), List::of);

            assertThat(componentDefinitionRegistry.getStaticComponentDefinitions())
                .extracting(ComponentDefinition::getName)
                .doesNotContain("slack");

            assertThat(componentDefinitionRegistry.getComponentDefinitions("slack")).isEmpty();
        }

        @Test
        public void testGetComponentDefinitionNamesTheSettingOfATurnedOffComponent() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            assertThatThrownBy(() -> componentDefinitionRegistry.getComponentDefinition("bash", 1))
                .hasMessageContaining("bytechef.component.bash.enabled=true");
            assertThatThrownBy(() -> componentDefinitionRegistry.getComponentDefinition("filesystem", 1))
                .hasMessageContaining("bytechef.component.filesystem.enabled=true");
            assertThatThrownBy(() -> componentDefinitionRegistry.getComponentDefinition("nonexistent", 1))
                .hasMessage("Component definition with name 'nonexistent' and version '1' not found");
        }

        @Test
        public void testIndexEntryWithMissingProviderClassIsSkipped() {
            ComponentIndex componentIndex = new ComponentIndex(
                List.of(
                    new ComponentIndex.Entry(
                        "ghost", 1, "Ghost", null, null, null, null, null, null, null, null, null, null, null, null,
                        "com.bytechef.component.ghost.DoesNotExistComponentHandler",
                        ComponentHandlerLoaderKind.DEFAULT)));

            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(componentIndex);

            assertThat(componentDefinitionRegistry.getStaticComponentDefinitions())
                .extracting(ComponentDefinition::getName)
                .contains("ghost");

            assertThat(componentDefinitionRegistry.getComponentDefinitions("ghost")).isEmpty();
        }

        @Test
        public void testIndexPathsNeverInvokeBulkEntriesSupplier() {
            AtomicInteger bulkLoadCount = new AtomicInteger();

            Supplier<List<ComponentHandlerEntry>> countingSupplier = () -> {
                bulkLoadCount.incrementAndGet();

                return List.of();
            };

            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(
                createSlackIndex(), List.of(), countingSupplier);

            componentDefinitionRegistry.getStaticComponentDefinitions();
            componentDefinitionRegistry.getComponentDefinition("slack", 1);
            componentDefinitionRegistry.getComponentDefinitions();

            assertThat(bulkLoadCount.get()).isZero();
        }

        @Test
        public void testGetActionDefinitionThroughIndexPath() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            ComponentDefinition slackComponentDefinition =
                componentDefinitionRegistry.getComponentDefinition("slack", 1);

            String actionName = slackComponentDefinition.getActions()
                .getFirst()
                .getName();

            assertThat(componentDefinitionRegistry.getActionDefinition("slack", 1, actionName)
                .getName()).isEqualTo(actionName);
        }

        @Test
        public void testStubOfClusterRootEntryReportsItsClusterElementTypes() {
            ComponentIndex componentIndex = new ComponentIndex(
                List.of(
                    new ComponentIndex.Entry(
                        "fakeRoot", 1, "Fake Root", null, null, null, null, null, null, null, null,
                        List.of(new ComponentIndex.ClusterElementTypeSummary("TOOLS", "tools", "Tools", true, false)),
                        null, null, null, "does.not.Matter", ComponentHandlerLoaderKind.DEFAULT)));

            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(componentIndex);

            ComponentDefinition stub = componentDefinitionRegistry.getStaticComponentDefinitions()
                .stream()
                .filter(componentDefinition -> "fakeRoot".equals(componentDefinition.getName()))
                .findFirst()
                .orElseThrow();

            assertThat(stub).isInstanceOf(ClusterRootComponentDefinition.class);

            assertThat(((ClusterRootComponentDefinition) stub).getClusterElementTypes())
                .extracting(ClusterElementType::key)
                .containsExactly("tools");

            assertThat(stub.getTitle()).contains("Fake Root");
            assertThat(stub.getVersion()).isEqualTo(1);
        }

        @Test
        public void testStubCarriesListViewMetadataFromSyntheticEntry() {
            ComponentIndex componentIndex = new ComponentIndex(
                List.of(
                    new ComponentIndex.Entry(
                        "fake", 3, "Fake", "A fake component.", "path:assets/fake.svg",
                        List.of(new ComponentIndex.CategorySummary("communication", "Communication")),
                        List.of("tag1"),
                        new ComponentIndex.ConnectionSummary(2, false),
                        List.of(new ComponentIndex.ItemSummary("doIt", "Do It", "Does it.")),
                        List.of(
                            new ComponentIndex.TriggerSummary("onEvent", "On Event", null, TriggerType.STATIC_WEBHOOK)),
                        List.of(
                            new ComponentIndex.ClusterElementSummary(
                                "myTool", "My Tool", null, "TOOLS", "tools", "Tools", true, false)),
                        null, null, List.of("channel"), UnifiedApiCategory.CRM, "does.not.Matter",
                        ComponentHandlerLoaderKind.DEFAULT)));

            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(componentIndex);

            ComponentDefinition stub = componentDefinitionRegistry.getStaticComponentDefinitions()
                .stream()
                .filter(componentDefinition -> "fake".equals(componentDefinition.getName()))
                .findFirst()
                .orElseThrow();

            assertThat(stub.getVersion()).isEqualTo(3);
            assertThat(stub.getTitle()).contains("Fake");
            assertThat(stub.getIcon()).contains("path:assets/fake.svg");
            assertThat(stub.getComponentCategories()
                .getFirst()
                .name()).isEqualTo("communication");
            assertThat(stub.getConnection()
                .orElseThrow()
                .getVersion()).isEqualTo(2);
            assertThat(stub.getConnection()
                .orElseThrow()
                .getAuthorizationRequired()).isFalse();
            assertThat(stub.getActions()).hasSize(1);
            assertThat(stub.getTriggers()
                .getFirst()
                .getType()).isEqualTo(TriggerType.STATIC_WEBHOOK);
            assertThat(stub.getClusterElements()
                .getFirst()
                .getType()
                .key()).isEqualTo("tools");
            assertThat(stub.getInputs()).hasSize(1);
            assertThat(stub.getUnifiedApi()
                .map(UnifiedApiDefinition::getCategory)).contains(UnifiedApiCategory.CRM);

            com.bytechef.platform.component.domain.ComponentDefinition domainComponentDefinition =
                new com.bytechef.platform.component.domain.ComponentDefinition(stub);

            assertThat(domainComponentDefinition.getUnifiedApiCategory()).isEqualTo(UnifiedApiCategory.CRM);
        }

        @Test
        public void testStubWithoutUnifiedApiCategoryHasNoUnifiedApi() {
            ComponentDefinitionRegistry componentDefinitionRegistry = createRegistry(createSlackIndex());

            ComponentDefinition slackStub = componentDefinitionRegistry.getStaticComponentDefinitions()
                .stream()
                .filter(componentDefinition -> "slack".equals(componentDefinition.getName()))
                .findFirst()
                .orElseThrow();

            assertThat(slackStub.getUnifiedApi()).isEmpty();

            com.bytechef.platform.component.domain.ComponentDefinition domainComponentDefinition =
                new com.bytechef.platform.component.domain.ComponentDefinition(slackStub);

            assertThat(domainComponentDefinition.getUnifiedApiCategory()).isNull();
        }

        @Test
        public void testCorruptTriggerTypeInIndexFallsBackToFullLoading() throws Exception {
            Path indexPath = tempDir.resolve(ComponentIndex.RESOURCE_PATH);

            Files.createDirectories(Objects.requireNonNull(indexPath.getParent()));
            Files.writeString(indexPath, """
                {"entries":[
                  {"name":"slack","version":1,"providerClassName":"com.bytechef.component.slack.SlackComponentHandler",
                   "loaderKind":"default","triggers":[{"name":"newMessage","type":"NOT_A_REAL_TRIGGER_TYPE"}]}
                ]}""");

            AtomicInteger bulkLoadCount = new AtomicInteger();

            Supplier<List<ComponentHandlerEntry>> countingSupplier = () -> {
                bulkLoadCount.incrementAndGet();

                return List.of();
            };

            try (URLClassLoader classLoader = new URLClassLoader(
                new URL[] {
                    tempDir.toUri()
                        .toURL()
                }, null)) {

                ApplicationProperties applicationProperties = new ApplicationProperties();
                ApplicationProperties.Component component = new ApplicationProperties.Component();

                component.setRegistry(new ApplicationProperties.Component.Registry());
                applicationProperties.setComponent(component);

                ComponentDefinitionRegistry componentDefinitionRegistry = new ComponentDefinitionRegistry(
                    applicationProperties, List.of(new SlackComponentHandler()), countingSupplier, List.of(),
                    () -> ComponentIndex.load(classLoader));

                List<ComponentDefinition> componentDefinitions =
                    componentDefinitionRegistry.getStaticComponentDefinitions();

                assertThat(componentDefinitions)
                    .filteredOn(componentDefinition -> "slack".equals(componentDefinition.getName()))
                    .singleElement()
                    .satisfies(slackComponentDefinition -> assertThat(slackComponentDefinition.getActions())
                        .anySatisfy(actionDefinition -> assertThat(actionDefinition.getProperties()).isNotEmpty()));
            }

            assertThat(bulkLoadCount.get()).isOne();
        }
    }

    private static Property getActionProperty(
        ComponentDefinitionRegistry componentDefinitionRegistry, String propertyName) throws Exception {

        return componentDefinitionRegistry.getActionProperty(
            "nestedLookup", 1, "find", propertyName, ParametersFactory.create(Map.of()),
            ParametersFactory.create((ComponentConnection) null), Map.of(), Mockito.mock(ActionContext.class));
    }
}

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

package com.bytechef.component.assetfile.action;

import static com.bytechef.component.assetfile.constant.AssetFileConstants.CREATED_AFTER;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.CREATED_BEFORE;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.LIMIT;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.MIME_TYPES;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.MODIFIED_AFTER;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.NAME;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.NAME_MATCH;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.SORT_BY;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.SORT_DIRECTION;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.SOURCE;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.TAG_IDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.component.assetfile.AssetFileContextResolver;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.tag.domain.Tag;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AssetFileFindActionTest {

    private static final int ENVIRONMENT = 2;
    private static final long PROJECT_ID = 9L;
    private static final long WORKSPACE_ID = 3L;
    private static final String WORKFLOW_ID = "workflow-1";

    private static final Instant DECEMBER_1 = toInstant(LocalDateTime.of(2026, 12, 1, 9, 0));
    private static final Instant DECEMBER_5 = toInstant(LocalDateTime.of(2026, 12, 5, 9, 0));
    private static final Instant DECEMBER_10 = toInstant(LocalDateTime.of(2026, 12, 10, 9, 0));

    private final AssetFileSystemFacade assetFileSystemFacade = mock(AssetFileSystemFacade.class);
    private final AssetFileTagService assetFileTagService = mock(AssetFileTagService.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

    private ActionDefinition actionDefinition;

    @BeforeEach
    void setUp() {
        Project project = mock(Project.class);
        ProjectWorkflow projectWorkflow = mock(ProjectWorkflow.class);

        when(projectWorkflow.getProjectId()).thenReturn(PROJECT_ID);
        when(project.getWorkspaceId()).thenReturn(WORKSPACE_ID);
        when(projectWorkflowService.getWorkflowProjectWorkflow(WORKFLOW_ID)).thenReturn(projectWorkflow);
        when(projectService.getProject(PROJECT_ID)).thenReturn(project);

        actionDefinition = AssetFileFindAction.of(
            assetFileSystemFacade, assetFileTagService,
            new AssetFileContextResolver(projectService, projectWorkflowService));

        List<AssetFile> assetFiles = List.of(
            assetFile(1L, "invoice-2026-11.pdf", "application/pdf", 300, AssetFileSource.USER_UPLOAD, DECEMBER_1),
            assetFile(2L, "Invoice-2026-12.PDF", "application/pdf", 100, AssetFileSource.AI_GENERATED, DECEMBER_5),
            assetFile(3L, "logo.png", "image/png", 500, AssetFileSource.USER_UPLOAD, DECEMBER_10),
            assetFile(4L, "notes.txt", "text/plain; charset=utf-8", 200, AssetFileSource.AI_GENERATED, DECEMBER_5));

        when(assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(WORKSPACE_ID, ENVIRONMENT, List.of()))
            .thenReturn(assetFiles);
    }

    @Test
    void testWithoutFiltersReturnsEveryFileNewestFirst() throws Exception {
        assertThat(performIds(Map.of())).containsExactly(3L, 2L, 4L, 1L);
    }

    @Test
    void testNameContainsIgnoresCase() throws Exception {
        assertThat(performIds(Map.of(NAME, "INVOICE"))).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void testNameGlob() throws Exception {
        assertThat(performIds(Map.of(NAME, "invoice-*-12.pdf", NAME_MATCH, "GLOB"))).containsExactly(2L);
    }

    @Test
    void testNameRegex() throws Exception {
        assertThat(performIds(Map.of(NAME, "^(logo|notes)\\.", NAME_MATCH, "REGEX")))
            .containsExactlyInAnyOrder(3L, 4L);
    }

    @Test
    void testInvalidNameRegexFailsBeforeLoadingFiles() {
        assertThatThrownBy(() -> performIds(Map.of(NAME, "invoice-(", NAME_MATCH, "REGEX")))
            .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(assetFileSystemFacade);
    }

    @Test
    void testMimeTypeFamilyAndExactTypeIgnoringParameters() throws Exception {
        assertThat(performIds(Map.of(MIME_TYPES, List.of("IMAGE/*", "text/plain"))))
            .containsExactlyInAnyOrder(3L, 4L);
    }

    @Test
    void testSource() throws Exception {
        assertThat(performIds(Map.of(SOURCE, "AI_GENERATED"))).containsExactlyInAnyOrder(2L, 4L);
    }

    @Test
    void testCreatedRangeIncludesTheStartAndExcludesTheEnd() throws Exception {
        Map<String, Object> inputParameters = Map.of(
            CREATED_AFTER, LocalDateTime.of(2026, 12, 5, 9, 0),
            CREATED_BEFORE, LocalDateTime.of(2026, 12, 10, 9, 0));

        assertThat(performIds(inputParameters)).containsExactlyInAnyOrder(2L, 4L);
    }

    @Test
    void testModifiedAfter() throws Exception {
        assertThat(performIds(Map.of(MODIFIED_AFTER, LocalDateTime.of(2026, 12, 6, 0, 0)))).containsExactly(3L);
    }

    @Test
    void testSortByNameDefaultsToAscending() throws Exception {
        assertThat(performIds(Map.of(SORT_BY, "NAME"))).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    void testSortBySizeDescendingByDefaultAndAscendingWhenAsked() throws Exception {
        assertThat(performIds(Map.of(SORT_BY, "SIZE"))).containsExactly(3L, 1L, 4L, 2L);
        assertThat(performIds(Map.of(SORT_BY, "SIZE", SORT_DIRECTION, "ASC"))).containsExactly(2L, 4L, 1L, 3L);
    }

    @Test
    void testEqualSortKeysAreOrderedById() throws Exception {
        assertThat(performIds(Map.of(SORT_BY, "CREATED_DATE", SORT_DIRECTION, "ASC")))
            .containsExactly(1L, 2L, 4L, 3L);
    }

    @Test
    void testLimitAppliesAfterSorting() throws Exception {
        assertThat(performIds(Map.of(SORT_BY, "NAME", LIMIT, 2))).containsExactly(1L, 2L);
    }

    @Test
    void testLimitBelowOneIsRejected() {
        assertThatThrownBy(() -> performIds(Map.of(LIMIT, 0)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("The limit must be at least 1");
    }

    @Test
    void testFiltersCombine() throws Exception {
        Map<String, Object> inputParameters = new HashMap<>();

        inputParameters.put(MIME_TYPES, List.of("application/pdf"));
        inputParameters.put(SOURCE, "USER_UPLOAD");

        assertThat(performIds(inputParameters)).containsExactly(1L);
    }

    @Test
    void testTagIdsArePassedToTheFacade() throws Exception {
        when(assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(WORKSPACE_ID, ENVIRONMENT, List.of(7L)))
            .thenReturn(List.of(assetFile(5L, "tagged.md", "text/markdown", 10, AssetFileSource.USER_UPLOAD, null)));

        assertThat(performIds(Map.of(TAG_IDS, List.of(7L)))).containsExactly(5L);
    }

    @Test
    void testTagOptionsAreSortedByNameAndFilteredBySearchText() throws Exception {
        when(assetFileTagService.getAllTags(WORKSPACE_ID))
            .thenReturn(List.of(new Tag(11L, "invoices"), new Tag(12L, "Archive"), new Tag(13L, "drafts")));

        assertThat(tagOptions(null)).extracting(Option::getLabel)
            .containsExactly("Archive", "drafts", "invoices");
        assertThat(tagOptions("IN")).extracting(Option::getValue)
            .containsExactly(11L);
    }

    private List<Long> performIds(Map<String, Object> inputParameters) throws Exception {
        Optional<? extends ActionDefinition.BasePerformFunction> performOptional = actionDefinition.getPerform();

        PerformFunction performFunction = (PerformFunction) performOptional.orElseThrow();

        Parameters parameters = MockParametersFactory.create(inputParameters);

        Object result = performFunction.apply(parameters, MockParametersFactory.create(Map.of()), actionContext());

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> assetFileMaps = (List<Map<String, Object>>) result;

        return assetFileMaps.stream()
            .map(assetFileMap -> (Long) assetFileMap.get("id"))
            .toList();
    }

    @SuppressWarnings("unchecked")
    private List<? extends Option<Long>> tagOptions(String searchText) throws Exception {
        List<? extends Property> properties = actionDefinition.getProperties();

        DynamicOptionsProperty<?> tagIdsProperty = properties.stream()
            .filter(property -> TAG_IDS.equals(property.getName()))
            .map(property -> (DynamicOptionsProperty<?>) property)
            .findFirst()
            .orElseThrow();

        Optional<OptionsDataSource<?>> optionsDataSourceOptional = tagIdsProperty.getOptionsDataSource();

        OptionsDataSource<?> optionsDataSource = optionsDataSourceOptional.orElseThrow();

        OptionsFunction<Long> optionsFunction = (OptionsFunction<Long>) optionsDataSource.getOptions();

        return optionsFunction.apply(
            MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of()), Map.of(), searchText,
            actionContext());
    }

    private static ActionContext actionContext() {
        ActionContext actionContext = mock(
            ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class));

        ActionContextAware actionContextAware = (ActionContextAware) actionContext;

        when(actionContextAware.getEnvironmentId()).thenReturn((long) ENVIRONMENT);
        when(actionContextAware.getWorkflowId()).thenReturn(WORKFLOW_ID);

        return actionContext;
    }

    private static AssetFile assetFile(
        long id, String name, String mimeType, long sizeBytes, AssetFileSource source, Instant date) {

        AssetFile assetFile = new AssetFile();

        assetFile.setCreatedDate(date);
        assetFile.setId(id);
        assetFile.setLastModifiedDate(date);
        assetFile.setMimeType(mimeType);
        assetFile.setName(name);
        assetFile.setSizeBytes(sizeBytes);
        assetFile.setSource(source);

        return assetFile;
    }

    private static Instant toInstant(LocalDateTime localDateTime) {
        ZonedDateTime zonedDateTime = localDateTime.atZone(ZoneId.systemDefault());

        return zonedDateTime.toInstant();
    }
}

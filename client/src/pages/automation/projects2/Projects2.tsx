import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import AgentsFilterLeftSidebarNav, {
    getAgentsFilter,
} from '@/pages/automation/agents/components/AgentsFilterLeftSidebarNav';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import getProjectAgentSummaries from '@/pages/automation/agents/utils/getProjectAgentSummaries';
import isScheduledAgent from '@/pages/automation/agents/utils/isScheduledAgent';
import DataSyncDialog from '@/pages/automation/data-syncs/components/DataSyncDialog';
import DataSyncsFilterLeftSidebarNav, {
    getDataSyncsFilter,
} from '@/pages/automation/data-syncs/components/DataSyncsFilterLeftSidebarNav';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import getProjectDataSyncSummaries from '@/pages/automation/data-syncs/utils/getProjectDataSyncSummaries';
import {PROJECTS_DOCUMENTATION_URL, getAutomationJourneySteps} from '@/pages/automation/journey/automationJourneySteps';
import ProjectDeploymentsPanel from '@/pages/automation/project/components/ProjectDeploymentsPanel';
import loadProject from '@/pages/automation/project/loadProject';
import ProjectAgentCreationActions from '@/pages/automation/projects/components/project-agent-list/ProjectAgentCreationActions';
import ProjectAgentList from '@/pages/automation/projects/components/project-agent-list/ProjectAgentList';
import ProjectDataSyncCreationActions from '@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncCreationActions';
import ProjectDataSyncList from '@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncList';
import ProjectWorkflowList from '@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowList';
import {FIRST_RUN_JOURNEY, useNewProjectActions} from '@/pages/automation/projects/components/useNewProjectActions';
import {useOpenProjects} from '@/pages/automation/projects/hooks/useOpenProjects';
import getContentFilterTitle from '@/pages/automation/projects/utils/getContentFilterTitle';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {getProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
import CategoryTagLeftSidebarNav from '@/shared/layout/CategoryTagLeftSidebarNav';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {Project} from '@/shared/middleware/automation/configuration';
import {DataSyncTriggerType} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetProjectCategoriesQuery} from '@/shared/queries/automation/projectCategories.queries';
import {useGetProjectTagsQuery} from '@/shared/queries/automation/projectTags.queries';
import {ProjectKeys, useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useQueryClient} from '@tanstack/react-query';
import {FilterXIcon, FolderIcon} from 'lucide-react';
import {useEffect, useMemo, useRef} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import CategoryGroupedRows from './components/CategoryGroupedRows';
import ProjectDeploymentRows from './components/ProjectDeploymentRows';
import ProjectListSkeleton, {ProjectListColumnHeader} from './components/ProjectListSkeleton';
import ProjectRow from './components/ProjectRow';
import {useProjectListControls} from './hooks/useProjectListControls';
import {
    EMPTY_PROJECT_STATUS_FILTER_MESSAGES,
    PROJECT_STATUS_FILTERS,
    PROJECT_STATUS_FILTER_LABELS,
    type ProjectStatusFilterType,
    countProjectsByStatusFilter,
    matchesProjectSearch,
    matchesProjectStatusFilter,
    sortProjects,
} from './utils/projectStatus';

const Projects2 = () => {
    const [searchParams] = useSearchParams();

    const agentsFilter = getAgentsFilter(searchParams);
    const dataSyncsFilter = getDataSyncsFilter(searchParams);

    const contentFilterSearchParam = agentsFilter
        ? `agents=${agentsFilter}`
        : dataSyncsFilter
          ? `dataSyncs=${dataSyncsFilter}`
          : undefined;

    const defaultTab = agentsFilter ? 'agents' : dataSyncsFilter ? 'dataSyncs' : 'workflows';

    const {handleTabChange, openProjects, setOpenProjects} = useOpenProjects(defaultTab);

    const scrollToProjectIdRef = useRef<number | undefined>(
        searchParams.get('tab') === 'deployments' ? Number(searchParams.get('projectId')) || undefined : undefined
    );

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const ff_1039 = useFeatureFlagsStore()('ff-1039');

    const queryClient = useQueryClient();

    const newProjectActions = useNewProjectActions({
        onProjectCreated: (projectId) => {
            scrollToProjectIdRef.current = projectId;

            setOpenProjects((previousOpenProjects) => new Map(previousOpenProjects).set(projectId, {tab: 'workflows'}));
        },
    });

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');

    const currentCategoryId = categoryId ? Number.parseInt(categoryId) : undefined;
    const currentTagId = tagId ? Number.parseInt(tagId) : undefined;

    const hasSidebarFilter =
        currentCategoryId !== undefined || currentTagId !== undefined || contentFilterSearchParam !== undefined;

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {
        data: categories,
        error: categoriesError,
        isLoading: categoriesIsLoading,
    } = useGetProjectCategoriesQuery(currentWorkspaceId!);

    const {
        data: projectGitConfigurations,
        error: projectGitConfigurationsError,
        isLoading: projectGitConfigurationsIsLoading,
    } = getProjectGitApi().useWorkspaceProjectGitConfigurationsQuery(currentWorkspaceId!, ff_1039);

    const {
        data: workspaceProjects,
        error: projectsError,
        isLoading: projectsIsLoading,
    } = useGetWorkspaceProjectsQuery({
        categoryId: currentCategoryId,
        id: currentWorkspaceId!,
        tagId: currentTagId,
    });

    const isRefetchingProjects =
        queryClient.isFetching({
            exact: true,
            queryKey: ProjectKeys.filteredProjects({
                categoryId: currentCategoryId,
                id: currentWorkspaceId!,
                tagId: currentTagId,
            }),
        }) > 0;

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetProjectTagsQuery();

    const {agents, agentsError, agentsIsLoading} = useAgents();

    const {dataSyncs, dataSyncsError, dataSyncsIsLoading} = useDataSyncs();

    const projects = useMemo(() => {
        if (agentsFilter) {
            const agentProjectIds = new Set(
                agents
                    .filter((agent) => agentsFilter === 'all' || isScheduledAgent(agent))
                    .map((agent) => +agent.projectId)
            );

            return workspaceProjects?.filter((project) => agentProjectIds.has(project.id!));
        }

        if (!dataSyncsFilter) {
            return workspaceProjects;
        }

        const dataSyncProjectIds = new Set(
            dataSyncs
                .filter(
                    (dataSync) => dataSyncsFilter === 'all' || dataSync.triggerType === DataSyncTriggerType.Schedule
                )
                .map((dataSync) => +dataSync.projectId)
        );

        return workspaceProjects?.filter((project) => dataSyncProjectIds.has(project.id!));
    }, [agents, agentsFilter, dataSyncs, dataSyncsFilter, workspaceProjects]);

    const maxRowCount = projects?.length ?? 0;

    const {
        groupByCategory,
        handleClearListFilters,
        handleColumnSortClick,
        listSearchText,
        sort,
        statusFilter,
        toolbarProps,
        updateListSearchParams,
    } = useProjectListControls<ProjectStatusFilterType>({
        allStatusFilter: 'all',
        maxRowCount,
        statusFilters: PROJECT_STATUS_FILTERS,
    });

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const listIsLoading =
        categoriesIsLoading ||
        projectGitConfigurationsIsLoading ||
        projectsIsLoading ||
        tagsIsLoading ||
        (!!agentsFilter && agentsIsLoading) ||
        (!!dataSyncsFilter && dataSyncsIsLoading);

    const isFirstRun = !hasSidebarFilter && projects?.length === 0;

    const searchedProjects = useMemo(
        () => (projects ?? []).filter((project) => matchesProjectSearch(project, listSearchText)),
        [listSearchText, projects]
    );

    const statusCounts = useMemo(() => countProjectsByStatusFilter(searchedProjects), [searchedProjects]);

    const visibleProjects = useMemo(
        () =>
            sortProjects(
                searchedProjects.filter((project) => matchesProjectStatusFilter(project, statusFilter)),
                sort
            ),
        [searchedProjects, sort, statusFilter]
    );

    const pageTitle = useMemo(() => {
        let filterTitle: string | undefined;

        if (currentCategoryId !== undefined) {
            filterTitle = categories?.find((category) => category.id === currentCategoryId)?.name ?? 'Category';
        } else if (currentTagId !== undefined) {
            const tagName = tags?.find((tag) => tag.id === currentTagId)?.name;

            filterTitle = tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return getContentFilterTitle({
            agentsFilter,
            allTitle: 'All projects',
            dataSyncsFilter,
            entityTitle: 'Projects',
            filterTitle,
        });
    }, [agentsFilter, categories, currentCategoryId, currentTagId, dataSyncsFilter, tags]);

    const agentSummariesByProjectId = useMemo(() => getProjectAgentSummaries(agents), [agents]);

    const dataSyncSummariesByProjectId = useMemo(() => getProjectDataSyncSummaries(dataSyncs), [dataSyncs]);

    const renderProjectRow = (project: Project) => {
        const openProject = openProjects.get(project.id!);
        const projectTagIds = project.tags?.map((tag) => tag.id);
        const agentSummary = agentSummariesByProjectId.get(project.id!);
        const agentCount = agentSummary?.count ?? 0;
        const dataSyncSummary = dataSyncSummariesByProjectId.get(project.id!);
        const dataSyncCount = dataSyncSummary?.count ?? 0;

        return (
            <ProjectRow
                activeTab={openProject?.tab}
                agentCount={agentCount}
                agentsActions={
                    agentCount > 0 ? <ProjectAgentCreationActions placement="tabRow" project={project} /> : undefined
                }
                agentsContent={<ProjectAgentList project={project} />}
                dataSyncCount={dataSyncCount}
                dataSyncsActions={
                    dataSyncCount > 0 ? (
                        <ProjectDataSyncCreationActions placement="tabRow" project={project} />
                    ) : undefined
                }
                dataSyncsContent={<ProjectDataSyncList project={project} />}
                dateKind={sort.key === 'published' ? 'published' : 'modified'}
                defaultTab={defaultTab}
                deploymentsContent={
                    <ProjectDeploymentsPanel
                        enabled
                        expandAll
                        expandedProjectDeploymentId={openProject?.expandedProjectDeploymentId}
                        onProjectDeploymentSaved={(projectDeploymentId) =>
                            handleTabChange(project.id!, 'deployments', projectDeploymentId)
                        }
                        project={project}
                        renderDeployments={(projectDeployments, deploymentContext) => (
                            <ProjectDeploymentRows
                                componentDefinitions={deploymentContext.componentDefinitions}
                                expandAll
                                expandedProjectDeploymentId={openProject?.expandedProjectDeploymentId}
                                project={project}
                                projectDeployments={projectDeployments}
                                tags={deploymentContext.tags}
                                taskDispatcherDefinitions={deploymentContext.taskDispatcherDefinitions}
                            />
                        )}
                    />
                }
                firstAgentPath={agentSummary?.firstAgentPath}
                firstDataSyncPath={dataSyncSummary?.firstDataSyncPath}
                key={project.id}
                onTabChange={(tab, expandedProjectDeploymentId) =>
                    handleTabChange(project.id!, tab, expandedProjectDeploymentId)
                }
                project={project}
                projectGitConfiguration={projectGitConfigurations?.find(
                    (projectGitConfiguration) => projectGitConfiguration.projectId === project.id
                )}
                remainingTags={tags?.filter((tag) => !projectTagIds?.includes(tag.id))}
                workflowsContent={
                    <ProjectWorkflowList
                        componentDefinitions={componentDefinitions}
                        project={project}
                        queryEnabled={!isRefetchingProjects}
                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                    />
                }
            />
        );
    };

    const showList = !isFirstRun && !(hasSidebarFilter && projects?.length === 0);

    useEffect(() => {
        void loadProject();
    }, []);

    useEffect(() => {
        if (!searchParams.has('projectId') && !searchParams.has('tab')) {
            return;
        }

        updateListSearchParams({projectId: undefined, tab: undefined});
    }, [searchParams, updateListSearchParams]);

    useEffect(() => {
        const scrollToProjectId = scrollToProjectIdRef.current;

        if (scrollToProjectId === undefined || !visibleProjects.some((project) => project.id === scrollToProjectId)) {
            return;
        }

        scrollToProjectIdRef.current = undefined;

        document.querySelector(`[data-project-id="${scrollToProjectId}"]`)?.scrollIntoView({block: 'start'});
    }, [visibleProjects]);

    return (
        <LayoutContainer
            header={
                listIsLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="Projects" />
                ) : (
                    projects && (
                        <Header
                            centerTitle={true}
                            position="main"
                            right={
                                <div className="flex items-center gap-2">
                                    {showList && (
                                        <ListToolbar
                                            counts={statusCounts}
                                            {...toolbarProps}
                                            filterLabels={PROJECT_STATUS_FILTER_LABELS}
                                            filters={PROJECT_STATUS_FILTERS}
                                            searchLabel="Search projects"
                                            searchPlaceholder="Search projects"
                                        />
                                    )}

                                    {newProjectActions.headerButton}
                                </div>
                            }
                            title={
                                <h1 className="flex items-baseline gap-2">
                                    <span className="truncate font-semibold">{pageTitle}</span>

                                    <span
                                        aria-label={`${projects.length} ${projects.length === 1 ? 'project' : 'projects'}`}
                                        className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                    >
                                        {projects.length}
                                    </span>
                                </h1>
                            }
                        />
                    )
                )
            }
            leftSidebarBody={
                <CategoryTagLeftSidebarNav
                    categories={categories}
                    categoriesIsLoading={categoriesIsLoading}
                    currentCategoryId={currentCategoryId}
                    currentTagId={currentTagId}
                    middleGroups={
                        <>
                            <AgentsFilterLeftSidebarNav currentAgentsFilter={agentsFilter} />

                            <DataSyncsFilterLeftSidebarNav currentDataSyncsFilter={dataSyncsFilter} />
                        </>
                    }
                    otherFilterActive={contentFilterSearchParam !== undefined}
                    preservedSearchParams={contentFilterSearchParam}
                    tags={tags}
                    tagsClassName="mb-0"
                    tagsEmptyMessage="No defined tags."
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="Projects" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader
                errors={[
                    agentsFilter ? agentsError : null,
                    categoriesError,
                    dataSyncsFilter ? dataSyncsError : null,
                    projectGitConfigurationsError,
                    projectsError,
                    tagsError,
                ]}
                loading={false}
            >
                {listIsLoading ? (
                    <ProjectListSkeleton />
                ) : showList ? (
                    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
                        <style>{LIST_VIEW_TRANSITION_CSS}</style>

                        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                            {visibleProjects.length > 0 && (
                                <ProjectListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                            )}

                            {visibleProjects.length > 0 ? (
                                <CategoryGroupedRows
                                    entries={visibleProjects}
                                    grouped={groupByCategory}
                                    label="Projects"
                                    renderRow={renderProjectRow}
                                    viewTransitionNamePrefix="project"
                                />
                            ) : (
                                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                                    <p className="text-sm text-content-neutral-secondary">
                                        {listSearchText
                                            ? `No projects match “${listSearchText.trim()}”.`
                                            : EMPTY_PROJECT_STATUS_FILTER_MESSAGES[statusFilter]}
                                    </p>

                                    <Button
                                        label={
                                            listSearchText && statusFilter !== 'all'
                                                ? 'Clear search and status'
                                                : listSearchText
                                                  ? 'Clear search'
                                                  : 'Show all'
                                        }
                                        onClick={handleClearListFilters}
                                        size="sm"
                                        variant="outline"
                                    />
                                </div>
                            )}
                        </div>
                    </div>
                ) : hasSidebarFilter ? (
                    <EmptyState
                        actions={
                            dataSyncsFilter && !agentsFilter ? (
                                <DataSyncDialog triggerNode={<Button label="Create Data Sync" />} />
                            ) : undefined
                        }
                        description="Try a different filter."
                        icon={<FilterXIcon />}
                        title="No matching projects"
                    />
                ) : (
                    <EmptyState
                        actions={newProjectActions.emptyStateButton}
                        description="A project groups related workflows. Build and test a workflow inside it, then publish and deploy it so it runs on its own."
                        docsLink={{href: PROJECTS_DOCUMENTATION_URL, label: 'How projects work'}}
                        icon={<FolderIcon />}
                        title="Create your first project"
                    >
                        <JourneySteps
                            aria-label="Getting started"
                            steps={getAutomationJourneySteps(FIRST_RUN_JOURNEY.stepStatuses)}
                        />
                    </EmptyState>
                )}
            </PageLoader>

            {newProjectActions.dialogs}
        </LayoutContainer>
    );
};

export default Projects2;

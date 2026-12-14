import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import getProjectAgentSummaries from '@/pages/automation/agents/utils/getProjectAgentSummaries';
import {PROJECTS_DOCUMENTATION_URL, getAutomationJourneySteps} from '@/pages/automation/journey/automationJourneySteps';
import ProjectDeploymentsPanel from '@/pages/automation/project/components/ProjectDeploymentsPanel';
import loadProject from '@/pages/automation/project/loadProject';
import ProjectAgentCreationActions from '@/pages/automation/projects/components/project-agent-list/ProjectAgentCreationActions';
import ProjectAgentList from '@/pages/automation/projects/components/project-agent-list/ProjectAgentList';
import {ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import ProjectWorkflowList from '@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowList';
import {FIRST_RUN_JOURNEY, useNewProjectActions} from '@/pages/automation/projects/components/useNewProjectActions';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {getProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import CategoryTagLeftSidebarNav from '@/shared/layout/CategoryTagLeftSidebarNav';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {Project} from '@/shared/middleware/automation/configuration';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetProjectCategoriesQuery} from '@/shared/queries/automation/projectCategories.queries';
import {useGetProjectTagsQuery} from '@/shared/queries/automation/projectTags.queries';
import {ProjectKeys, useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useQueryClient} from '@tanstack/react-query';
import {FilterXIcon, FolderIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useRef} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';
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

interface OpenProjectI {
    expandedProjectDeploymentId?: number;
    tab: ProjectListItemTabType;
}

const getInitialOpenProjects = (
    searchParams: URLSearchParams,
    locationState: unknown,
    retainedOpenProjects?: Map<number, OpenProjectI>
) => {
    const openProjects = new Map<number, OpenProjectI>(retainedOpenProjects);

    const projectId = Number(searchParams.get('projectId'));

    if (projectId && searchParams.get('tab') === 'deployments') {
        openProjects.set(projectId, {
            expandedProjectDeploymentId: (locationState as {projectDeploymentId?: number} | null)?.projectDeploymentId,
            tab: 'deployments',
        });
    }

    return openProjects;
};

const Projects2 = () => {
    const [searchParams] = useSearchParams();

    const location = useLocation();

    const [openProjects, setOpenProjects] = useRetainedListState<Map<number, OpenProjectI>>(
        'automationProjects',
        (retainedOpenProjects) => getInitialOpenProjects(searchParams, location.state, retainedOpenProjects)
    );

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

    const hasSidebarFilter = currentCategoryId !== undefined || currentTagId !== undefined;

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
        data: projects,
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
        categoriesIsLoading || projectGitConfigurationsIsLoading || projectsIsLoading || tagsIsLoading;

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
        if (currentCategoryId !== undefined) {
            return categories?.find((category) => category.id === currentCategoryId)?.name ?? 'Category';
        }

        if (currentTagId !== undefined) {
            const tagName = tags?.find((tag) => tag.id === currentTagId)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All projects';
    }, [categories, currentCategoryId, currentTagId, tags]);

    const {agents} = useAgents();

    const agentSummariesByProjectId = useMemo(() => getProjectAgentSummaries(agents), [agents]);

    const handleTabChange = useCallback(
        (projectId: number, tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => {
            setOpenProjects((previousOpenProjects) => {
                const nextOpenProjects = new Map(previousOpenProjects);

                if (tab) {
                    nextOpenProjects.set(projectId, {expandedProjectDeploymentId, tab});
                } else {
                    nextOpenProjects.delete(projectId);
                }

                return nextOpenProjects;
            });
        },
        [setOpenProjects]
    );

    const renderProjectRow = (project: Project) => {
        const openProject = openProjects.get(project.id!);
        const projectTagIds = project.tags?.map((tag) => tag.id);
        const agentSummary = agentSummariesByProjectId.get(project.id!);
        const agentCount = agentSummary?.count ?? 0;

        return (
            <ProjectRow
                activeTab={openProject?.tab}
                agentCount={agentCount}
                agentsActions={
                    agentCount > 0 ? <ProjectAgentCreationActions placement="tabRow" project={project} /> : undefined
                }
                agentsContent={<ProjectAgentList project={project} />}
                dateKind={sort.key === 'published' ? 'published' : 'modified'}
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
                errors={[categoriesError, projectGitConfigurationsError, projectsError, tagsError]}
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

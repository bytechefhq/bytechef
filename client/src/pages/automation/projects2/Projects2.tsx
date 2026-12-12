import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {Skeleton} from '@/components/ui/skeleton';
import {PROJECTS_DOCUMENTATION_URL, getAutomationJourneySteps} from '@/pages/automation/journey/automationJourneySteps';
import ProjectDeploymentsPanel from '@/pages/automation/project/components/ProjectDeploymentsPanel';
import loadProject from '@/pages/automation/project/loadProject';
import {ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import ProjectWorkflowList from '@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowList';
import {FIRST_RUN_JOURNEY, useNewProjectActions} from '@/pages/automation/projects/components/useNewProjectActions';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS, runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {getProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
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
import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon, FilterXIcon, FolderIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import ProjectDeploymentRows from './components/ProjectDeploymentRows';
import ProjectRow from './components/ProjectRow';
import {PROJECT_ROW_AREA_CLASS_NAMES, PROJECT_ROW_GRID_CLASS_NAME} from './components/projectRowGrid';
import {
    DEFAULT_PROJECT_SORT,
    DEFAULT_PROJECT_SORT_DIRECTIONS,
    PROJECT_SORT_KEYS,
    PROJECT_SORT_KEY_LABELS,
    PROJECT_STATUS_FILTERS,
    PROJECT_STATUS_FILTER_LABELS,
    type ProjectSortKeyType,
    type ProjectStatusFilterType,
    countProjectsByStatusFilter,
    getProjectSortDirectionLabel,
    groupProjectsByCategory,
    matchesProjectSearch,
    matchesProjectStatusFilter,
    sortProjects,
} from './utils/projectStatus';

const SKELETON_ROW_COUNT = 8;

const EMPTY_STATUS_FILTER_MESSAGES: Record<ProjectStatusFilterType, string> = {
    all: 'No projects to show.',
    neverPublished: 'Every project has been published.',
    published: 'No project is published without changes.',
    unpublishedChanges: 'No published project has changes waiting.',
};

interface OpenProjectI {
    expandedProjectDeploymentId?: number;
    tab: ProjectListItemTabType;
}

const getInitialOpenProjects = (searchParams: URLSearchParams, locationState: unknown) => {
    const openProjects = new Map<number, OpenProjectI>();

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

    const [listSearchText, setListSearchText] = useState('');
    const [openProjects, setOpenProjects] = useState<Map<number, OpenProjectI>>(() =>
        getInitialOpenProjects(searchParams, location.state)
    );
    const [searchText, setSearchText] = useState('');

    const scrollToProjectIdRef = useRef<number | undefined>(openProjects.keys().next().value);
    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const ff_1039 = useFeatureFlagsStore()('ff-1039');

    const queryClient = useQueryClient();

    const newProjectActions = useNewProjectActions({
        onProjectCreated: (projectId) => {
            scrollToProjectIdRef.current = projectId;

            setOpenProjects((previousOpenProjects) => new Map(previousOpenProjects).set(projectId, {tab: 'workflows'}));
        },
    });

    useSlashToSearch(searchInputRef);

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');

    const currentCategoryId = categoryId ? Number.parseInt(categoryId) : undefined;
    const currentTagId = tagId ? Number.parseInt(tagId) : undefined;

    const hasSidebarFilter = currentCategoryId !== undefined || currentTagId !== undefined;

    const statusFilter = parseListFilter<ProjectStatusFilterType>(
        searchParams.get('status'),
        PROJECT_STATUS_FILTERS,
        'all'
    );
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByCategory = searchParams.get('group') === 'category';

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

    const {updateListSearchParams} = useListSearchParams(maxRowCount);

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const listIsLoading =
        categoriesIsLoading || projectGitConfigurationsIsLoading || projectsIsLoading || tagsIsLoading;

    const isFirstRun = !hasSidebarFilter && projects?.length === 0;

    const sort = useMemo(
        () =>
            parseSort<ProjectSortKeyType>(
                sortKeyParam,
                sortDirectionParam,
                PROJECT_SORT_KEYS,
                DEFAULT_PROJECT_SORT,
                DEFAULT_PROJECT_SORT_DIRECTIONS
            ),
        [sortDirectionParam, sortKeyParam]
    );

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
        []
    );

    const handleStatusFilterChange = (nextStatusFilter: ProjectStatusFilterType) =>
        updateListSearchParams({status: nextStatusFilter === 'all' ? undefined : nextStatusFilter});

    const handleSortChange = (nextSort: ListSortI<ProjectSortKeyType>) =>
        updateListSearchParams({
            dir: nextSort.direction === DEFAULT_PROJECT_SORT_DIRECTIONS[nextSort.key] ? undefined : nextSort.direction,
            sort: nextSort.key === DEFAULT_PROJECT_SORT.key ? undefined : nextSort.key,
        });

    const handleColumnSortClick = (key: ProjectSortKeyType) =>
        handleSortChange(getNextSort(sort, key, DEFAULT_PROJECT_SORT_DIRECTIONS));

    const handleGroupByCategoryChange = (nextGroupByCategory: boolean) =>
        updateListSearchParams({group: nextGroupByCategory ? 'category' : undefined});

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        runListViewTransition(() => setListSearchText(nextSearchText), maxRowCount);
    };

    const handleClearListFilters = () => {
        setSearchText('');
        setListSearchText('');

        handleStatusFilterChange('all');
    };

    const renderProjectRow = (project: Project) => {
        const openProject = openProjects.get(project.id!);
        const projectTagIds = project.tags?.map((tag) => tag.id);

        return (
            <ProjectRow
                activeTab={openProject?.tab}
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
                                            defaultSortDirections={DEFAULT_PROJECT_SORT_DIRECTIONS}
                                            filterLabels={PROJECT_STATUS_FILTER_LABELS}
                                            filters={PROJECT_STATUS_FILTERS}
                                            groupLabel="Group by category"
                                            grouped={groupByCategory}
                                            onFilterChange={handleStatusFilterChange}
                                            onGroupedChange={handleGroupByCategoryChange}
                                            onSearchTextChange={handleSearchTextChange}
                                            onSortChange={handleSortChange}
                                            searchInputRef={searchInputRef}
                                            searchLabel="Search projects"
                                            searchPlaceholder="Search projects"
                                            searchText={searchText}
                                            sort={sort}
                                            sortDirectionLabel={getProjectSortDirectionLabel}
                                            sortKeyLabels={PROJECT_SORT_KEY_LABELS}
                                            sortKeys={PROJECT_SORT_KEYS}
                                            statusFilter={statusFilter}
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
                    <div
                        className={twMerge(
                            LIST_CONTAINER_CLASS_NAME,
                            'flex w-full flex-col gap-3 self-start px-4 pt-1 pb-6 3xl:mx-auto 3xl:w-4/5'
                        )}
                    >
                        <style>{LIST_VIEW_TRANSITION_CSS}</style>

                        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                            {visibleProjects.length > 0 && (
                                <ProjectListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                            )}

                            {visibleProjects.length > 0 ? (
                                groupByCategory ? (
                                    <ul role="list">
                                        {groupProjectsByCategory(visibleProjects).map((categoryGroup) => (
                                            <li
                                                className="border-b border-stroke-neutral-secondary last:border-b-0"
                                                key={categoryGroup.categoryId ?? 'none'}
                                            >
                                                <h3
                                                    className={twMerge(
                                                        PROJECT_ROW_GRID_CLASS_NAME,
                                                        'min-h-10 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/60 py-1.5'
                                                    )}
                                                    style={{
                                                        viewTransitionName: `project-category-${categoryGroup.categoryId ?? 'none'}`,
                                                    }}
                                                >
                                                    <span className="col-[2/-1] flex min-w-0 items-center gap-2">
                                                        <FolderIcon
                                                            aria-hidden="true"
                                                            className="size-4 flex-none text-content-neutral-secondary"
                                                        />

                                                        <span className="truncate text-sm font-semibold text-content-neutral-primary">
                                                            {categoryGroup.categoryName}
                                                        </span>

                                                        <span className="text-xs text-content-neutral-secondary tabular-nums">
                                                            {categoryGroup.projects.length}
                                                        </span>
                                                    </span>
                                                </h3>

                                                <ul aria-label={categoryGroup.categoryName} role="list">
                                                    {categoryGroup.projects.map(renderProjectRow)}
                                                </ul>
                                            </li>
                                        ))}
                                    </ul>
                                ) : (
                                    <ul aria-label="Projects" role="list">
                                        {visibleProjects.map(renderProjectRow)}
                                    </ul>
                                )
                            ) : (
                                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                                    <p className="text-sm text-content-neutral-secondary">
                                        {listSearchText
                                            ? `No projects match “${listSearchText.trim()}”.`
                                            : EMPTY_STATUS_FILTER_MESSAGES[statusFilter]}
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

interface ProjectListColumnHeaderProps {
    onColumnSortClick?: (key: ProjectSortKeyType) => void;
    sort?: ListSortI<ProjectSortKeyType>;
}

const COLUMN_HEADER_TEXT_CLASS_NAME =
    'inline-flex h-5 items-center text-xs font-medium tracking-wide text-content-neutral-secondary uppercase';

const ProjectListColumnHeader = ({onColumnSortClick, sort}: ProjectListColumnHeaderProps) => {
    const renderSortableColumn = (key: ProjectSortKeyType) => {
        const label = PROJECT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        const isActive = sort.key === key;

        const nextDirection = isActive
            ? sort.direction === 'asc'
                ? 'desc'
                : 'asc'
            : DEFAULT_PROJECT_SORT_DIRECTIONS[key];

        let directionIcon = (
            <ArrowUpDownIcon
                aria-hidden="true"
                className="size-3 opacity-0 transition-opacity group-hover/sort:opacity-100 group-focus-visible/sort:opacity-100"
            />
        );

        if (isActive) {
            directionIcon =
                sort.direction === 'asc' ? (
                    <ArrowUpIcon aria-hidden="true" className="size-3" />
                ) : (
                    <ArrowDownIcon aria-hidden="true" className="size-3" />
                );
        }

        return (
            <button
                aria-label={`${label}: sort ${getProjectSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                aria-pressed={isActive}
                className={twMerge(
                    COLUMN_HEADER_TEXT_CLASS_NAME,
                    'group/sort -mx-1.5 gap-1 rounded px-1.5 transition-colors hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                    isActive && 'text-content-brand-primary hover:text-content-brand-primary'
                )}
                onClick={() => onColumnSortClick(key)}
                title={`Sort ${getProjectSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                type="button"
            >
                {label}

                {directionIcon}
            </button>
        );
    };

    const dateKey: ProjectSortKeyType = sort?.key === 'published' ? 'published' : 'modified';

    return (
        <div
            className={twMerge(
                PROJECT_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={PROJECT_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.counts, COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Contents
            </span>

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.tags, COLUMN_HEADER_TEXT_CLASS_NAME)}>Tags</span>

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.status, COLUMN_HEADER_TEXT_CLASS_NAME)}>Status</span>

            <span className={PROJECT_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn(dateKey)}</span>

            <span className={PROJECT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const ProjectListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading projects"
        className={twMerge(
            LIST_CONTAINER_CLASS_NAME,
            'flex w-full flex-col gap-3 self-start px-4 3xl:mx-auto 3xl:w-4/5'
        )}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <ProjectListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div
                    className={twMerge(
                        PROJECT_ROW_GRID_CLASS_NAME,
                        'min-h-12 border-b border-stroke-neutral-secondary py-2 last:border-b-0 @4xl/list2:py-0'
                    )}
                    key={index}
                >
                    <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                    <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.name, 'h-4 w-40')} />

                    <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.counts, 'h-4 w-28')} />

                    <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.tags, 'h-5 w-12 rounded-full')} />

                    <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.status, 'h-5 w-24')} />

                    <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.date, 'h-4 w-20')} />

                    <span className={PROJECT_ROW_AREA_CLASS_NAMES.menu} />
                </div>
            ))}
        </div>
    </div>
);

export default Projects2;

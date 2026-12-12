import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {ButtonGroup} from '@/components/ui/button-group';
import {DropdownMenu, DropdownMenuContent, DropdownMenuTrigger} from '@/components/ui/dropdown-menu';
import {AUTOMATION_STEPS} from '@/ee/pages/embedded/automations/Automations';
import AutomationExecutionsSheet from '@/ee/pages/embedded/automations/components/automation-executions-sheet/AutomationExecutionsSheet';
import {AutomationProjectListItemTabType} from '@/ee/pages/embedded/automations/components/automation-project-list/AutomationProjectListItemTabs';
import {useAutomationProjectListDialogs} from '@/ee/pages/embedded/automations/components/automation-project-list/useAutomationProjectListDialogs';
import AutomationProjectsFilterSidebar, {
    AutomationProjectFilterType,
} from '@/ee/pages/embedded/automations/components/automation-projects-filter-sidebar/AutomationProjectsFilterSidebar';
import {useAutomationsPageActions} from '@/ee/pages/embedded/automations/hooks/useAutomationsPageActions';
import IntegrationListSkeleton, {
    IntegrationListColumnHeader,
} from '@/ee/pages/embedded/integrations2/components/IntegrationListSkeleton';
import {INTEGRATION_ROW_GRID_CLASS_NAME} from '@/ee/pages/embedded/integrations2/components/integrationRowGrid';
import {
    DEFAULT_PROJECT_SORT,
    DEFAULT_PROJECT_SORT_DIRECTIONS,
    EMPTY_PROJECT_STATUS_FILTER_MESSAGES,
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
} from '@/pages/automation/projects2/utils/projectStatus';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS, runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    useAutomationProjectCategoriesQuery,
    useAutomationProjectTagsQuery,
    useAutomationProjectsQuery,
} from '@/shared/middleware/graphql';
import {ChevronDownIcon, FilterXIcon, FolderIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import AutomationProjectRow from './components/AutomationProjectRow';
import {type AutomationProjectListEntryI, toAutomationProjectListEntries} from './utils/automationProjectListEntries';

const getInitialOpenProjects = (
    searchParams: URLSearchParams,
    retainedOpenProjects?: Map<string, AutomationProjectListItemTabType>
) => {
    const openProjects = new Map<string, AutomationProjectListItemTabType>(retainedOpenProjects);

    const projectId = searchParams.get('projectId');

    if (projectId) {
        openProjects.set(projectId, searchParams.get('tab') === 'configurations' ? 'configurations' : 'workflows');
    }

    return openProjects;
};

const Automations2 = () => {
    const [searchParams] = useSearchParams();

    const [listSearchText, setListSearchText] = useState('');
    const [openProjects, setOpenProjects] = useRetainedListState<Map<string, AutomationProjectListItemTabType>>(
        'embeddedAutomationProjects',
        (retainedOpenProjects) => getInitialOpenProjects(searchParams, retainedOpenProjects)
    );
    const [searchText, setSearchText] = useState('');

    const scrollToProjectIdRef = useRef<string | undefined>(searchParams.get('projectId') ?? undefined);
    const searchInputRef = useRef<HTMLInputElement>(null);

    useSlashToSearch(searchInputRef);

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');

    const hasSidebarFilter = !!categoryId || !!tagId;

    const statusFilter = parseListFilter<ProjectStatusFilterType>(
        searchParams.get('status'),
        PROJECT_STATUS_FILTERS,
        'all'
    );
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByCategory = searchParams.get('group') === 'category';

    const {
        data: projectsData,
        error: projectsError,
        isLoading: projectsIsLoading,
    } = useAutomationProjectsQuery({environmentId: String(DEVELOPMENT_ENVIRONMENT)});

    const {
        data: categoriesData,
        error: categoriesError,
        isLoading: categoriesIsLoading,
    } = useAutomationProjectCategoriesQuery();

    const {data: tagsData, error: tagsError, isLoading: tagsIsLoading} = useAutomationProjectTagsQuery();

    const categories = categoriesData?.automationProjectCategories;
    const tags = tagsData?.automationProjectTags;
    const projects = projectsData?.automationProjects;

    const allProjects = useMemo(() => projects ?? [], [projects]);

    const {
        createMenuItems,
        dialogs: pageDialogs,
        handleCreateWorkflow,
        handleDeleteWorkflow,
        handleEditProject,
        handleEditProjectSource,
        handleEditWorkflow,
        handleImportWorkflow,
        handleNewProject,
        handleUpdateTags,
        newlyCreatedProjectId,
        openWorkflowEditor,
    } = useAutomationsPageActions({categories, projects: allProjects, tags});

    const sidebarProjects = useMemo(
        () =>
            allProjects.filter((project) => {
                if (categoryId) {
                    return project.categoryId === categoryId;
                }

                if (tagId) {
                    return project.tagIds.includes(tagId);
                }

                return true;
            }),
        [allProjects, categoryId, tagId]
    );

    const maxRowCount = sidebarProjects.length;

    const {updateListSearchParams} = useListSearchParams(maxRowCount);

    const listIsLoading = categoriesIsLoading || projectsIsLoading || tagsIsLoading;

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

    const searchedEntries = useMemo(
        () =>
            toAutomationProjectListEntries(sidebarProjects, categories).filter((entry) =>
                matchesProjectSearch(entry, listSearchText)
            ),
        [categories, listSearchText, sidebarProjects]
    );

    const statusCounts = useMemo(() => countProjectsByStatusFilter(searchedEntries), [searchedEntries]);

    const visibleEntries = useMemo(
        () =>
            sortProjects(
                searchedEntries.filter((entry) => matchesProjectStatusFilter(entry, statusFilter)),
                sort
            ),
        [searchedEntries, sort, statusFilter]
    );

    const pageTitle = useMemo(() => {
        if (categoryId) {
            return categories?.find((category) => category.id === categoryId)?.name ?? 'Category';
        }

        if (tagId) {
            const tagName = tags?.find((tag) => tag.id === tagId)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All projects';
    }, [categories, categoryId, tagId, tags]);

    const handleTabChange = useCallback(
        (projectId: string, tab?: AutomationProjectListItemTabType) => {
            setOpenProjects((previousOpenProjects) => {
                const nextOpenProjects = new Map(previousOpenProjects);

                if (tab) {
                    nextOpenProjects.set(projectId, tab);
                } else {
                    nextOpenProjects.delete(projectId);
                }

                return nextOpenProjects;
            });
        },
        [setOpenProjects]
    );

    const {
        dialogs: listDialogs,
        openConfigurationDialog,
        openPublishDialog,
    } = useAutomationProjectListDialogs((projectId) => handleTabChange(projectId, 'configurations'));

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

    const renderCreateButton = (label: string, className?: string) => (
        <ButtonGroup className={className}>
            <Button aria-label="Create Project" label={label} onClick={handleNewProject} />

            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button aria-label="More ways to create a project">
                        <ChevronDownIcon />
                    </Button>
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">{createMenuItems}</DropdownMenuContent>
            </DropdownMenu>
        </ButtonGroup>
    );

    const renderProjectRow = (entry: AutomationProjectListEntryI) => (
        <AutomationProjectRow
            activeTab={openProjects.get(entry.id)}
            dateKind={sort.key === 'published' ? 'published' : 'modified'}
            entry={entry}
            key={entry.id}
            onCreateConfiguration={(project) => openConfigurationDialog({project})}
            onCreateWorkflow={handleCreateWorkflow}
            onDeleteWorkflow={handleDeleteWorkflow}
            onEditConfiguration={(project, configuration) => openConfigurationDialog({configuration, project})}
            onEditProject={handleEditProject}
            onEditProjectSource={handleEditProjectSource}
            onEditWorkflow={handleEditWorkflow}
            onImportWorkflow={handleImportWorkflow}
            onPublishProject={openPublishDialog}
            onSelectWorkflow={openWorkflowEditor}
            onTabChange={(tab) => handleTabChange(entry.id, tab)}
            onUpdateConfigurationVersion={(project, configuration) =>
                openConfigurationDialog({configuration, project, updateProjectVersion: true})
            }
            onUpdateTags={handleUpdateTags}
            tags={tags ?? []}
        />
    );

    const showList = !isFirstRun && sidebarProjects.length > 0;

    useEffect(() => {
        if (!newlyCreatedProjectId) {
            return;
        }

        scrollToProjectIdRef.current = newlyCreatedProjectId;

        handleTabChange(newlyCreatedProjectId, 'workflows');
    }, [handleTabChange, newlyCreatedProjectId]);

    useEffect(() => {
        if (!searchParams.has('projectId') && !searchParams.has('tab')) {
            return;
        }

        updateListSearchParams({projectId: undefined, tab: undefined});
    }, [searchParams, updateListSearchParams]);

    useEffect(() => {
        const scrollToProjectId = scrollToProjectIdRef.current;

        if (scrollToProjectId === undefined || !visibleEntries.some((entry) => entry.id === scrollToProjectId)) {
            return;
        }

        scrollToProjectIdRef.current = undefined;

        document.querySelector(`[data-automation-project-id="${scrollToProjectId}"]`)?.scrollIntoView({block: 'start'});
    }, [visibleEntries]);

    let header = <ListHeaderSkeleton />;

    if (!listIsLoading && isFirstRun) {
        header = <Header centerTitle position="main" title="Automations" />;
    } else if (!listIsLoading && projects) {
        header = (
            <Header
                centerTitle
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

                        {renderCreateButton('New Project')}
                    </div>
                }
                title={
                    <h1 className="flex items-baseline gap-2">
                        <span className="truncate font-semibold">{pageTitle}</span>

                        <span
                            aria-label={`${sidebarProjects.length} ${sidebarProjects.length === 1 ? 'project' : 'projects'}`}
                            className="text-base font-medium text-content-neutral-secondary tabular-nums"
                        >
                            {sidebarProjects.length}
                        </span>
                    </h1>
                }
            />
        );
    }

    let content = <IntegrationListSkeleton label="Loading projects" />;

    if (!listIsLoading && showList) {
        content = (
            <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
                <style>{LIST_VIEW_TRANSITION_CSS}</style>

                <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                    {visibleEntries.length > 0 && (
                        <IntegrationListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                    )}

                    {visibleEntries.length > 0 ? (
                        groupByCategory ? (
                            <ul role="list">
                                {groupProjectsByCategory(visibleEntries).map((categoryGroup) => (
                                    <li
                                        className="border-b border-stroke-neutral-secondary last:border-b-0"
                                        key={categoryGroup.categoryId ?? 'none'}
                                    >
                                        <h3
                                            className={twMerge(
                                                INTEGRATION_ROW_GRID_CLASS_NAME,
                                                'min-h-10 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/60 py-1.5'
                                            )}
                                            style={{
                                                viewTransitionName: `automation-project-category-${categoryGroup.categoryId ?? 'none'}`,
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
                                {visibleEntries.map(renderProjectRow)}
                            </ul>
                        )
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
        );
    } else if (!listIsLoading && hasSidebarFilter) {
        content = (
            <EmptyState description="Try a different filter." icon={<FilterXIcon />} title="No matching projects" />
        );
    } else if (!listIsLoading) {
        content = (
            <EmptyState
                actions={renderCreateButton('Create Project', 'mx-auto')}
                description="A project groups the workflow templates that ship with your product. Your connected users start from these templates and adjust their own copies in the embedded workflow builder."
                icon={<FolderIcon />}
                title="Create your first project"
            >
                <JourneySteps aria-label="Getting started" steps={AUTOMATION_STEPS} />
            </EmptyState>
        );
    }

    return (
        <LayoutContainer
            header={header}
            leftSidebarBody={
                <AutomationProjectsFilterSidebar
                    categories={categories}
                    categoriesIsLoading={categoriesIsLoading}
                    filterData={{
                        id: categoryId || tagId || undefined,
                        type: tagId ? AutomationProjectFilterType.Tag : AutomationProjectFilterType.Category,
                    }}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="Automations" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[categoriesError, projectsError, tagsError]} loading={false}>
                {content}
            </PageLoader>

            {pageDialogs}

            {listDialogs}

            <AutomationExecutionsSheet />
        </LayoutContainer>
    );
};

export default Automations2;

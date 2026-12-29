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
import {EMBEDDED_AUTOMATIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import IntegrationListSkeleton, {
    IntegrationListColumnHeader,
} from '@/ee/pages/embedded/integrations2/components/IntegrationListSkeleton';
import CategoryGroupedRows from '@/pages/automation/projects2/components/CategoryGroupedRows';
import {useProjectListControls} from '@/pages/automation/projects2/hooks/useProjectListControls';
import {
    EMPTY_PROJECT_STATUS_FILTER_MESSAGES,
    PROJECT_STATUS_FILTERS,
    PROJECT_STATUS_FILTER_LABELS,
    type ProjectStatusFilterType,
    countProjectsByStatusFilter,
    matchesProjectSearch,
    matchesProjectStatusFilter,
    sortProjects,
} from '@/pages/automation/projects2/utils/projectStatus';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useListArrival} from '@/shared/hooks/useListArrival';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    useAutomationProjectCategoriesQuery,
    useAutomationProjectTagsQuery,
    useAutomationProjectsQuery,
} from '@/shared/middleware/graphql';
import {ChevronDownIcon, FilterXIcon, FolderIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useRef} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import AutomationProjectRow from './components/AutomationProjectRow';
import {type AutomationProjectListEntryI, toAutomationProjectListEntries} from './utils/automationProjectListEntries';

const Automations2 = () => {
    const [searchParams] = useSearchParams();

    const [openProjects, setOpenProjects] = useRetainedListState<Map<string, AutomationProjectListItemTabType>>(
        'embeddedAutomationProjects',
        (retainedOpenProjects) => new Map(retainedOpenProjects)
    );

    const scrollToProjectIdRef = useRef<string | undefined>(undefined);

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');

    const hasSidebarFilter = !!categoryId || !!tagId;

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

    const {
        groupByCategory,
        handleClearListFilters,
        handleClearSearch,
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

    const listIsLoading = categoriesIsLoading || projectsIsLoading || tagsIsLoading;

    const isFirstRun = !hasSidebarFilter && projects?.length === 0;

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

    const sidebarProjectIds = useMemo(
        () => (listIsLoading || !projects ? undefined : sidebarProjects.map((project) => project.id)),
        [listIsLoading, projects, sidebarProjects]
    );

    const handleProjectArrive = (projectId: string) => {
        handleClearSearch();

        handleTabChange(projectId, searchParams.get('tab') === 'configurations' ? 'configurations' : 'workflows');
    };

    const {arrivedId: arrivedProjectId} = useListArrival({
        itemIds: sidebarProjectIds,
        itemName: 'project',
        onArrive: handleProjectArrive,
        paramName: 'projectId',
    });

    const {
        dialogs: listDialogs,
        openConfigurationDialog,
        openPublishDialog,
    } = useAutomationProjectListDialogs((projectId) => handleTabChange(projectId, 'configurations'));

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
            arrived={entry.id === arrivedProjectId}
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
        if (searchParams.has('projectId') || !searchParams.has('tab')) {
            return;
        }

        updateListSearchParams({tab: undefined});
    }, [searchParams, updateListSearchParams]);

    useEffect(() => {
        const scrollToProjectId = scrollToProjectIdRef.current;

        if (
            listIsLoading ||
            scrollToProjectId === undefined ||
            !visibleEntries.some((entry) => entry.id === scrollToProjectId)
        ) {
            return;
        }

        scrollToProjectIdRef.current = undefined;

        document.querySelector(`[data-automation-project-id="${scrollToProjectId}"]`)?.scrollIntoView({block: 'start'});
    }, [listIsLoading, visibleEntries]);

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
                                {...toolbarProps}
                                filterLabels={PROJECT_STATUS_FILTER_LABELS}
                                filters={PROJECT_STATUS_FILTERS}
                                searchLabel="Search projects"
                                searchPlaceholder="Search projects"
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
                        <CategoryGroupedRows
                            entries={visibleEntries}
                            grouped={groupByCategory}
                            label="Projects"
                            renderRow={renderProjectRow}
                            viewTransitionNamePrefix="automation-project"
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
                docsLink={{href: EMBEDDED_AUTOMATIONS_DOCUMENTATION_URL, label: 'How automations work'}}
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

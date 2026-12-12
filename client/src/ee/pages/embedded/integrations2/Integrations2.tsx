import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {ButtonGroup} from '@/components/ui/button-group';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {EMBEDDED_INTEGRATIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import IntegrationInstanceConfigurationsPanel from '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsPanel';
import IntegrationInstanceConfigurationWorkflowExecutionsSheet from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet';
import IntegrationDialog, {IntegrationUsageType} from '@/ee/pages/embedded/integrations/components/IntegrationDialog';
import NewIntegrationCodeWorkflowDialog from '@/ee/pages/embedded/integrations/components/NewIntegrationCodeWorkflowDialog';
import UnifiedApiLeftSidebarNav from '@/ee/pages/embedded/integrations/components/UnifiedApiLeftSidebarNav';
import {IntegrationListItemTabType} from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItemTabs';
import IntegrationWorkflowList from '@/ee/pages/embedded/integrations/components/integration-workflow-list/IntegrationWorkflowList';
import {Integration} from '@/ee/shared/middleware/embedded/configuration';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetIntegrationCategoriesQuery} from '@/ee/shared/queries/embedded/integrationCategories.queries';
import {useGetIntegrationTagsQuery} from '@/ee/shared/queries/embedded/integrationTags.quries';
import {IntegrationKeys, useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import {
    DEFAULT_PROJECT_SORT,
    DEFAULT_PROJECT_SORT_DIRECTIONS,
    PROJECT_SORT_KEYS,
    PROJECT_SORT_KEY_LABELS,
    type ProjectSortKeyType,
    getProjectSortDirectionLabel,
    groupProjectsByCategory,
    matchesProjectSearch,
    sortProjects,
} from '@/pages/automation/projects2/utils/projectStatus';
import ImportCodeWorkflowDialog from '@/pages/platform/code-workflow/components/ImportCodeWorkflowDialog';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS, runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import CategoryTagLeftSidebarNav from '@/shared/layout/CategoryTagLeftSidebarNav';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon, CodeIcon, FileUpIcon, FilterXIcon, FolderIcon, PlusIcon, SquareIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useNavigate, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import IntegrationConfigurationRows from './components/IntegrationConfigurationRows';
import IntegrationListSkeleton, {IntegrationListColumnHeader} from './components/IntegrationListSkeleton';
import IntegrationRow2 from './components/IntegrationRow2';
import {INTEGRATION_ROW_GRID_CLASS_NAME} from './components/integrationRowGrid';
import {
    EMPTY_INTEGRATION_STATUS_FILTER_MESSAGES,
    INTEGRATION_STATUS_FILTERS,
    INTEGRATION_STATUS_FILTER_LABELS,
    type IntegrationStatusFilterType,
    countIntegrationsByStatusFilter,
    matchesIntegrationStatusFilter,
} from './utils/integrationStatus';

const INTEGRATION_STEPS = [
    {id: 'createIntegration', label: 'Create an integration', status: 'current' as const},
    {id: 'publishVersion', label: 'Publish a version', status: 'upcoming' as const},
    {id: 'createInstanceConfiguration', label: 'Create an instance configuration', status: 'upcoming' as const},
];

const getInitialOpenIntegrations = (
    searchParams: URLSearchParams,
    retainedOpenIntegrations?: Map<number, IntegrationListItemTabType>
) => {
    const openIntegrations = new Map<number, IntegrationListItemTabType>(retainedOpenIntegrations);

    const integrationId = Number(searchParams.get('integrationId'));

    if (integrationId && searchParams.get('tab') === 'configurations') {
        openIntegrations.set(integrationId, 'configurations');
    }

    return openIntegrations;
};

const Integrations2 = () => {
    const [searchParams] = useSearchParams();

    const [listSearchText, setListSearchText] = useState('');
    const [openIntegrations, setOpenIntegrations] = useRetainedListState<Map<number, IntegrationListItemTabType>>(
        'embeddedIntegrations',
        (retainedOpenIntegrations) => getInitialOpenIntegrations(searchParams, retainedOpenIntegrations)
    );
    const [searchText, setSearchText] = useState('');
    const [showImportCodeWorkflowDialog, setShowImportCodeWorkflowDialog] = useState(false);
    const [showIntegrationDialog, setShowIntegrationDialog] = useState(false);
    const [showNewCodeWorkflowDialog, setShowNewCodeWorkflowDialog] = useState(false);

    const scrollToIntegrationIdRef = useRef<number | undefined>(
        searchParams.get('tab') === 'configurations'
            ? Number(searchParams.get('integrationId')) || undefined
            : undefined
    );
    const searchInputRef = useRef<HTMLInputElement>(null);

    const ff_743 = useFeatureFlagsStore()('ff-743');

    const navigate = useNavigate();

    const queryClient = useQueryClient();

    useSlashToSearch(searchInputRef);

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');
    const unifiedApiCategory = searchParams.get('unifiedApiCategory') ?? undefined;

    const currentCategoryId = categoryId ? Number.parseInt(categoryId) : undefined;
    const currentTagId = tagId ? Number.parseInt(tagId) : undefined;

    const hasSidebarFilter = currentCategoryId !== undefined || currentTagId !== undefined || !!unifiedApiCategory;

    const statusFilter = parseListFilter<IntegrationStatusFilterType>(
        searchParams.get('status'),
        INTEGRATION_STATUS_FILTERS,
        'all'
    );
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByCategory = searchParams.get('group') === 'category';

    const {
        data: integrations,
        error: integrationsError,
        isLoading: integrationsIsLoading,
    } = useGetIntegrationsQuery({categoryId: currentCategoryId, tagId: currentTagId});

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {
        data: categories,
        error: categoriesError,
        isLoading: categoriesIsLoading,
    } = useGetIntegrationCategoriesQuery();

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetIntegrationTagsQuery();

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const maxRowCount = integrations?.length ?? 0;

    const {updateListSearchParams} = useListSearchParams(maxRowCount);

    const listIsLoading = categoriesIsLoading || integrationsIsLoading || tagsIsLoading;

    const isFirstRun = !hasSidebarFilter && integrations?.length === 0;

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

    const searchedIntegrations = useMemo(
        () => (integrations ?? []).filter((integration) => matchesProjectSearch(integration, listSearchText)),
        [integrations, listSearchText]
    );

    const statusCounts = useMemo(() => countIntegrationsByStatusFilter(searchedIntegrations), [searchedIntegrations]);

    const visibleIntegrations = useMemo(
        () =>
            sortProjects(
                searchedIntegrations.filter((integration) => matchesIntegrationStatusFilter(integration, statusFilter)),
                sort
            ),
        [searchedIntegrations, sort, statusFilter]
    );

    const hasOpenConfigurationsTab = useMemo(
        () => Array.from(openIntegrations.values()).includes('configurations'),
        [openIntegrations]
    );

    const pageTitle = useMemo(() => {
        if (currentCategoryId !== undefined) {
            return categories?.find((category) => category.id === currentCategoryId)?.name ?? 'Category';
        }

        if (currentTagId !== undefined) {
            const tagName = tags?.find((tag) => tag.id === currentTagId)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All integrations';
    }, [categories, currentCategoryId, currentTagId, tags]);

    const handleTabChange = useCallback(
        (integrationId: number, tab?: IntegrationListItemTabType) => {
            setOpenIntegrations((previousOpenIntegrations) => {
                const nextOpenIntegrations = new Map(previousOpenIntegrations);

                if (tab) {
                    nextOpenIntegrations.set(integrationId, tab);
                } else {
                    nextOpenIntegrations.delete(integrationId);
                }

                return nextOpenIntegrations;
            });
        },
        [setOpenIntegrations]
    );

    const handleIntegrationCreated = (integrationId: number | void, usage: IntegrationUsageType) => {
        if (!integrationId) {
            return;
        }

        scrollToIntegrationIdRef.current = integrationId;

        handleTabChange(integrationId, usage === 'connectionOnly' ? 'actions' : 'workflows');
    };

    const handleStatusFilterChange = (nextStatusFilter: IntegrationStatusFilterType) =>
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

    const createMenuItems = (
        <>
            <DropdownMenuItem onClick={() => setShowIntegrationDialog(true)}>
                <PlusIcon className="mr-2 size-4" />
                New Integration
            </DropdownMenuItem>

            <DropdownMenuSeparator />

            <DropdownMenuItem onClick={() => setShowNewCodeWorkflowDialog(true)}>
                <CodeIcon className="mr-2 size-4" />
                New Code Integration
            </DropdownMenuItem>

            <DropdownMenuItem onClick={() => setShowImportCodeWorkflowDialog(true)}>
                <FileUpIcon className="mr-2 size-4" />
                Import Code Integration
            </DropdownMenuItem>
        </>
    );

    const renderCreateButton = (label: string, className?: string) => (
        <ButtonGroup className={className}>
            <Button aria-label="Create Integration" label={label} onClick={() => setShowIntegrationDialog(true)} />

            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button aria-label="More ways to create an integration">
                        <ChevronDownIcon />
                    </Button>
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">{createMenuItems}</DropdownMenuContent>
            </DropdownMenu>
        </ButtonGroup>
    );

    const renderIntegrationRow = (integration: Integration) => {
        const integrationTagIds = integration.tags?.map((tag) => tag.id);

        const componentVersion = componentDefinitions
            ? (componentDefinitions.find(
                  (componentDefinition) => componentDefinition.name === integration.componentName
              )?.version ?? 1)
            : undefined;

        return (
            <IntegrationRow2
                activeTab={openIntegrations.get(integration.id!)}
                componentVersion={componentVersion}
                configurationsContent={
                    <IntegrationInstanceConfigurationsPanel
                        enabled
                        integration={integration}
                        renderConfigurations={(configurations, configurationContext) => (
                            <IntegrationConfigurationRows
                                componentDefinitions={configurationContext.componentDefinitions}
                                configurations={configurations}
                                tags={configurationContext.tags}
                                taskDispatcherDefinitions={configurationContext.taskDispatcherDefinitions}
                            />
                        )}
                    />
                }
                dateKind={sort.key === 'published' ? 'published' : 'modified'}
                integration={integration}
                key={integration.id}
                onTabChange={(tab) => handleTabChange(integration.id!, tab)}
                remainingTags={tags?.filter((tag) => !integrationTagIds?.includes(tag.id))}
                workflowsContent={
                    <IntegrationWorkflowList
                        componentDefinitions={componentDefinitions}
                        integration={integration}
                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                    />
                }
            />
        );
    };

    const showList = !isFirstRun && !(hasSidebarFilter && integrations?.length === 0);

    useEffect(() => {
        if (!searchParams.has('integrationId') && !searchParams.has('tab')) {
            return;
        }

        updateListSearchParams({integrationId: undefined, tab: undefined});
    }, [searchParams, updateListSearchParams]);

    useEffect(() => {
        const scrollToIntegrationId = scrollToIntegrationIdRef.current;

        if (
            scrollToIntegrationId === undefined ||
            !visibleIntegrations.some((integration) => integration.id === scrollToIntegrationId)
        ) {
            return;
        }

        scrollToIntegrationIdRef.current = undefined;

        document.querySelector(`[data-integration-id="${scrollToIntegrationId}"]`)?.scrollIntoView({block: 'start'});
    }, [visibleIntegrations]);

    let header = <ListHeaderSkeleton />;

    if (!listIsLoading && isFirstRun) {
        header = <Header centerTitle position="main" title="Integrations" />;
    } else if (!listIsLoading && integrations) {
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
                                filterLabels={INTEGRATION_STATUS_FILTER_LABELS}
                                filters={INTEGRATION_STATUS_FILTERS}
                                groupLabel="Group by category"
                                grouped={groupByCategory}
                                onFilterChange={handleStatusFilterChange}
                                onGroupedChange={handleGroupByCategoryChange}
                                onSearchTextChange={handleSearchTextChange}
                                onSortChange={handleSortChange}
                                searchInputRef={searchInputRef}
                                searchLabel="Search integrations"
                                searchPlaceholder="Search integrations"
                                searchText={searchText}
                                sort={sort}
                                sortDirectionLabel={getProjectSortDirectionLabel}
                                sortKeyLabels={PROJECT_SORT_KEY_LABELS}
                                sortKeys={PROJECT_SORT_KEYS}
                                statusFilter={statusFilter}
                            />
                        )}

                        {renderCreateButton('New Integration')}
                    </div>
                }
                title={
                    <h1 className="flex items-baseline gap-2">
                        <span className="truncate font-semibold">{pageTitle}</span>

                        <span
                            aria-label={`${integrations.length} ${integrations.length === 1 ? 'integration' : 'integrations'}`}
                            className="text-base font-medium text-content-neutral-secondary tabular-nums"
                        >
                            {integrations.length}
                        </span>
                    </h1>
                }
            />
        );
    }

    let content = <IntegrationListSkeleton />;

    if (!listIsLoading && showList) {
        content = (
            <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
                <style>{LIST_VIEW_TRANSITION_CSS}</style>

                <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                    {visibleIntegrations.length > 0 && (
                        <IntegrationListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                    )}

                    {visibleIntegrations.length > 0 ? (
                        groupByCategory ? (
                            <ul role="list">
                                {groupProjectsByCategory(visibleIntegrations).map((categoryGroup) => (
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
                                                viewTransitionName: `integration-category-${categoryGroup.categoryId ?? 'none'}`,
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
                                            {categoryGroup.projects.map(renderIntegrationRow)}
                                        </ul>
                                    </li>
                                ))}
                            </ul>
                        ) : (
                            <ul aria-label="Integrations" role="list">
                                {visibleIntegrations.map(renderIntegrationRow)}
                            </ul>
                        )
                    ) : (
                        <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                            <p className="text-sm text-content-neutral-secondary">
                                {listSearchText
                                    ? `No integrations match “${listSearchText.trim()}”.`
                                    : EMPTY_INTEGRATION_STATUS_FILTER_MESSAGES[statusFilter]}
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
            <EmptyState description="Try a different filter." icon={<FilterXIcon />} title="No matching integrations" />
        );
    } else if (!listIsLoading) {
        content = (
            <EmptyState
                actions={renderCreateButton('Create Integration', 'mx-auto')}
                description="An integration connects your product to a third-party app, like Slack or HubSpot. You build its workflows here, and your users turn it on from inside your product."
                docsLink={{href: EMBEDDED_INTEGRATIONS_DOCUMENTATION_URL, label: 'How integrations work'}}
                icon={<SquareIcon />}
                title="Create your first integration"
            >
                <JourneySteps aria-label="Getting started" steps={INTEGRATION_STEPS} />
            </EmptyState>
        );
    }

    return (
        <LayoutContainer
            header={header}
            leftSidebarBody={
                <CategoryTagLeftSidebarNav
                    categories={categories}
                    categoriesIsLoading={categoriesIsLoading}
                    currentCategoryId={currentCategoryId}
                    currentTagId={currentTagId}
                    extraGroups={ff_743 && <UnifiedApiLeftSidebarNav currentUnifiedApiCategory={unifiedApiCategory} />}
                    otherFilterActive={!!unifiedApiCategory}
                    tags={tags}
                    tagsClassName={ff_743 ? '' : 'mb-0'}
                    tagsEmptyMessage="No tags."
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="Integrations" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[categoriesError, integrationsError, tagsError]} loading={false}>
                {content}
            </PageLoader>

            {hasOpenConfigurationsTab && (
                <WorkflowReadOnlyProvider value={{useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery}}>
                    <IntegrationInstanceConfigurationWorkflowExecutionsSheet />
                </WorkflowReadOnlyProvider>
            )}

            {showIntegrationDialog && (
                <IntegrationDialog
                    integration={undefined}
                    onClose={(integration) => {
                        setShowIntegrationDialog(false);

                        if (integration) {
                            void navigate(
                                `/embedded/integrations/${integration.id}/integration-workflows/${integration.integrationWorkflowIds![0]}`
                            );
                        }
                    }}
                    onSuccess={handleIntegrationCreated}
                />
            )}

            {showImportCodeWorkflowDialog && (
                <ImportCodeWorkflowDialog
                    deployUrl="/api/embedded/internal/integrations/deploy"
                    description="Upload a built code integration. If a code integration for the same component exists, it is redeployed."
                    fileFieldName="integrationFile"
                    onClose={() => setShowImportCodeWorkflowDialog(false)}
                    onImported={() => queryClient.invalidateQueries({queryKey: IntegrationKeys.integrations})}
                    title="Import Code Integration"
                />
            )}

            {showNewCodeWorkflowDialog && (
                <NewIntegrationCodeWorkflowDialog onClose={() => setShowNewCodeWorkflowDialog(false)} />
            )}
        </LayoutContainer>
    );
};

export default Integrations2;

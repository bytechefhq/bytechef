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
import {getIntegrationArrivalTab} from '@/ee/pages/embedded/integrations/utils/getIntegrationArrivalTab';
import {Integration} from '@/ee/shared/middleware/embedded/configuration';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetIntegrationCategoriesQuery} from '@/ee/shared/queries/embedded/integrationCategories.queries';
import {useGetIntegrationTagsQuery} from '@/ee/shared/queries/embedded/integrationTags.quries';
import {IntegrationKeys, useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import CategoryGroupedRows from '@/pages/automation/projects2/components/CategoryGroupedRows';
import {useProjectListControls} from '@/pages/automation/projects2/hooks/useProjectListControls';
import {matchesProjectSearch, sortProjects} from '@/pages/automation/projects2/utils/projectStatus';
import ImportCodeWorkflowDialog from '@/pages/platform/code-workflow/components/ImportCodeWorkflowDialog';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import BetaBadge from '@/shared/components/BetaBadge';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useListArrival} from '@/shared/hooks/useListArrival';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import CategoryTagLeftSidebarNav from '@/shared/layout/CategoryTagLeftSidebarNav';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon, CodeIcon, FileUpIcon, FilterXIcon, PlusIcon, SquareIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useNavigate, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import IntegrationConfigurationRows from './components/IntegrationConfigurationRows';
import IntegrationListSkeleton, {IntegrationListColumnHeader} from './components/IntegrationListSkeleton';
import IntegrationRow2 from './components/IntegrationRow2';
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

    const [openIntegrations, setOpenIntegrations] = useRetainedListState<Map<number, IntegrationListItemTabType>>(
        'embeddedIntegrations',
        (retainedOpenIntegrations) => getInitialOpenIntegrations(searchParams, retainedOpenIntegrations)
    );
    const [showImportCodeWorkflowDialog, setShowImportCodeWorkflowDialog] = useState(false);
    const [showIntegrationDialog, setShowIntegrationDialog] = useState(false);
    const [showNewCodeWorkflowDialog, setShowNewCodeWorkflowDialog] = useState(false);

    const scrollToIntegrationIdRef = useRef<number | undefined>(
        searchParams.get('tab') === 'configurations'
            ? Number(searchParams.get('integrationId')) || undefined
            : undefined
    );

    const canCreateIntegration = useHasEmbeddedScope('INTEGRATION_CREATE', UNION_ENVIRONMENT_ID);

    const ff_743 = useFeatureFlagsStore()('ff-743');

    const navigate = useNavigate();

    const queryClient = useQueryClient();

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');
    const unifiedApiCategory = searchParams.get('unifiedApiCategory') ?? undefined;

    const currentCategoryId = categoryId ? Number.parseInt(categoryId) : undefined;
    const currentTagId = tagId ? Number.parseInt(tagId) : undefined;

    const hasSidebarFilter = currentCategoryId !== undefined || currentTagId !== undefined || !!unifiedApiCategory;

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

    const {
        groupByCategory,
        handleClearListFilters,
        handleColumnSortClick,
        listSearchText,
        sort,
        statusFilter,
        toolbarProps,
        updateListSearchParams,
    } = useProjectListControls<IntegrationStatusFilterType>({
        allStatusFilter: 'all',
        maxRowCount,
        statusFilters: INTEGRATION_STATUS_FILTERS,
    });

    const listIsLoading = categoriesIsLoading || integrationsIsLoading || tagsIsLoading;

    const isFirstRun = !hasSidebarFilter && integrations?.length === 0;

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

    const visibleIntegrationIds = useMemo(
        () => (listIsLoading ? undefined : visibleIntegrations.map((integration) => integration.id)),
        [listIsLoading, visibleIntegrations]
    );

    const handleIntegrationArrive = (arrivedIntegrationId: string) => {
        const integration = visibleIntegrations.find(
            (visibleIntegration) => String(visibleIntegration.id) === arrivedIntegrationId
        );

        if (!integration?.id) {
            return;
        }

        const tab = openIntegrations.get(integration.id) ?? getIntegrationArrivalTab(integration);

        if (tab) {
            handleTabChange(integration.id, tab);
        }
    };

    const {arrivedId: arrivedIntegrationId} = useListArrival({
        itemIds: visibleIntegrationIds,
        itemName: 'integration',
        onArrive: handleIntegrationArrive,
        paramName: 'integrationId',
    });

    const handleIntegrationCreated = (integrationId: number | void, usage: IntegrationUsageType) => {
        if (!integrationId) {
            return;
        }

        scrollToIntegrationIdRef.current = integrationId;

        handleTabChange(integrationId, usage === 'connectionOnly' ? 'actions' : 'workflows');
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
                <BetaBadge className="ml-auto" />
            </DropdownMenuItem>

            <DropdownMenuItem onClick={() => setShowImportCodeWorkflowDialog(true)}>
                <FileUpIcon className="mr-2 size-4" />
                Import Code Integration
                <BetaBadge className="ml-auto" />
            </DropdownMenuItem>
        </>
    );

    const renderCreateButton = (label: string, className?: string) =>
        canCreateIntegration && (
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
                arrived={integration.id !== undefined && String(integration.id) === arrivedIntegrationId}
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
                                {...toolbarProps}
                                filterLabels={INTEGRATION_STATUS_FILTER_LABELS}
                                filters={INTEGRATION_STATUS_FILTERS}
                                searchLabel="Search integrations"
                                searchPlaceholder="Search integrations"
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
                        <CategoryGroupedRows
                            entries={visibleIntegrations}
                            grouped={groupByCategory}
                            label="Integrations"
                            renderRow={renderIntegrationRow}
                            viewTransitionNamePrefix="integration"
                        />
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

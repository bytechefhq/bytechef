import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import IntegrationInstanceConfigurationsEmptyState from '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsEmptyState';
import IntegrationInstanceConfigurationDialog from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog';
import {useMcpWorkflowIdsByConfigurationId} from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/useMcpWorkflowIdsByConfigurationId';
import IntegrationInstanceConfigurationWorkflowExecutionsSheet from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet';
import {IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetIntegrationInstanceConfigurationTagsQuery} from '@/ee/shared/queries/embedded/integrationInstanceConfigurationTags.queries';
import {useGetIntegrationInstanceConfigurationsQuery} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {
    LIST_BODY_CLASS_NAME,
    LIST_CONTAINER_CLASS_NAME,
    LIST_GROUP_HEADER_CLASS_NAME,
} from '@/shared/components/list2/ListToolbar';
import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS, runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {LeftSidebarNav, LeftSidebarNavItem} from '@/shared/layout/LeftSidebarNav';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {FilterXIcon, Settings2Icon, TagIcon} from 'lucide-react';
import {ReactNode, useMemo, useRef, useState} from 'react';
import InlineSVG from 'react-inlinesvg';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import ConfigurationListSkeleton, {ConfigurationListColumnHeader} from './components/ConfigurationListSkeleton';
import ConfigurationRow from './components/ConfigurationRow';
import {useLatestPublishedIntegrationVersions} from './hooks/useLatestPublishedIntegrationVersions';
import {
    CONFIGURATION_SORT_KEYS,
    CONFIGURATION_SORT_KEY_LABELS,
    CONFIGURATION_STATUS_FILTERS,
    CONFIGURATION_STATUS_FILTER_LABELS,
    type ConfigurationSortKeyType,
    type ConfigurationStatusFilterType,
    DEFAULT_CONFIGURATION_SORT,
    DEFAULT_CONFIGURATION_SORT_DIRECTIONS,
    EMPTY_CONFIGURATION_STATUS_FILTER_MESSAGES,
    countConfigurationsByStatusFilter,
    getConfigurationSortDirectionLabel,
    groupConfigurationsByIntegration,
    matchesConfigurationSearch,
    matchesConfigurationStatusFilter,
    sortConfigurations,
} from './utils/configurationStatus';

const UNIFIED_API_CATEGORIES = [
    {id: 'accounting', name: 'Accounting'},
    {id: 'commerce', name: 'Commerce'},
    {id: 'crm', name: 'CRM'},
];

const IntegrationInstanceConfigurations2 = () => {
    const canCreateConfiguration = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_CREATE');

    const [searchParams] = useSearchParams();

    const [listSearchText, setListSearchText] = useState('');
    const [openConfigurationIds, setOpenConfigurationIds] = useState<Set<number>>(new Set());
    const [searchText, setSearchText] = useState('');

    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const ff_743 = useFeatureFlagsStore()('ff-743');

    const mcpWorkflowIdsByConfigurationId = useMcpWorkflowIdsByConfigurationId();

    useSlashToSearch(searchInputRef);

    const integrationIdParam = searchParams.get('integrationId');
    const tagIdParam = searchParams.get('tagId');
    const unifiedApiCategory = searchParams.get('unifiedApiCategory') ?? undefined;

    const currentIntegrationId = integrationIdParam ? Number.parseInt(integrationIdParam) : undefined;
    const currentTagId = tagIdParam ? Number.parseInt(tagIdParam) : undefined;

    const hasSidebarFilter = currentIntegrationId !== undefined || currentTagId !== undefined;

    const statusFilter = parseListFilter<ConfigurationStatusFilterType>(
        searchParams.get('status'),
        CONFIGURATION_STATUS_FILTERS,
        'all'
    );
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByIntegration = searchParams.get('group') !== 'none';

    const {
        data: integrations,
        error: integrationsError,
        isLoading: integrationsIsLoading,
    } = useGetIntegrationsQuery({
        includeAllFields: false,
        integrationInstanceConfigurations: true,
    });

    const {
        data: configurations,
        error: configurationsError,
        isLoading: configurationsIsLoading,
    } = useGetIntegrationInstanceConfigurationsQuery({
        environmentId: currentEnvironmentId,
        integrationId: currentIntegrationId,
        tagId: currentTagId,
    });

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetIntegrationInstanceConfigurationTagsQuery();

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const listIsLoading = configurationsIsLoading || integrationsIsLoading || tagsIsLoading;

    const maxRowCount = configurations?.length ?? 0;

    const {updateListSearchParams} = useListSearchParams(maxRowCount);

    const latestPublishedVersions = useLatestPublishedIntegrationVersions(configurations);

    const isFirstRun = !hasSidebarFilter && configurations?.length === 0;

    const sort = useMemo(
        () =>
            parseSort<ConfigurationSortKeyType>(
                sortKeyParam,
                sortDirectionParam,
                CONFIGURATION_SORT_KEYS,
                DEFAULT_CONFIGURATION_SORT,
                DEFAULT_CONFIGURATION_SORT_DIRECTIONS
            ),
        [sortDirectionParam, sortKeyParam]
    );

    const searchedConfigurations = useMemo(
        () =>
            (configurations ?? []).filter((configuration) => matchesConfigurationSearch(configuration, listSearchText)),
        [configurations, listSearchText]
    );

    const statusCounts = useMemo(
        () => countConfigurationsByStatusFilter(searchedConfigurations, latestPublishedVersions),
        [latestPublishedVersions, searchedConfigurations]
    );

    const visibleConfigurations = useMemo(
        () =>
            sortConfigurations(
                searchedConfigurations.filter((configuration) =>
                    matchesConfigurationStatusFilter(configuration, latestPublishedVersions, statusFilter)
                ),
                sort
            ),
        [latestPublishedVersions, searchedConfigurations, sort, statusFilter]
    );

    const pageTitle = useMemo(() => {
        if (currentIntegrationId !== undefined) {
            return integrations?.find((integration) => integration.id === currentIntegrationId)?.name ?? 'Integration';
        }

        if (currentTagId !== undefined) {
            const tagName = tags?.find((tag) => tag.id === currentTagId)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All configurations';
    }, [currentIntegrationId, currentTagId, integrations, tags]);

    const handleOpenChange = (configurationId: number, open: boolean) =>
        setOpenConfigurationIds((previousOpenConfigurationIds) => {
            const nextOpenConfigurationIds = new Set(previousOpenConfigurationIds);

            if (open) {
                nextOpenConfigurationIds.add(configurationId);
            } else {
                nextOpenConfigurationIds.delete(configurationId);
            }

            return nextOpenConfigurationIds;
        });

    const visibleConfigurationIds = useMemo(
        () => (listIsLoading ? undefined : visibleConfigurations.map((configuration) => configuration.id)),
        [listIsLoading, visibleConfigurations]
    );

    const {arrivedId: arrivedConfigurationId} = useListArrival({
        itemIds: visibleConfigurationIds,
        itemName: 'instance configuration',
        onArrive: (configurationId) => handleOpenChange(Number(configurationId), true),
        paramName: 'integrationInstanceConfigurationId',
    });

    const handleStatusFilterChange = (nextStatusFilter: ConfigurationStatusFilterType) =>
        updateListSearchParams({status: nextStatusFilter === 'all' ? undefined : nextStatusFilter});

    const handleSortChange = (nextSort: ListSortI<ConfigurationSortKeyType>) =>
        updateListSearchParams({
            dir:
                nextSort.direction === DEFAULT_CONFIGURATION_SORT_DIRECTIONS[nextSort.key]
                    ? undefined
                    : nextSort.direction,
            sort: nextSort.key === DEFAULT_CONFIGURATION_SORT.key ? undefined : nextSort.key,
        });

    const handleColumnSortClick = (key: ConfigurationSortKeyType) =>
        handleSortChange(getNextSort(sort, key, DEFAULT_CONFIGURATION_SORT_DIRECTIONS));

    const handleGroupByIntegrationChange = (nextGroupByIntegration: boolean) =>
        updateListSearchParams({group: nextGroupByIntegration ? undefined : 'none'});

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        runListViewTransition(() => setListSearchText(nextSearchText), maxRowCount);
    };

    const handleClearListFilters = () => {
        setSearchText('');
        setListSearchText('');

        handleStatusFilterChange('all');
    };

    const renderConfigurationRow = (configuration: IntegrationInstanceConfiguration, nested: boolean) => {
        const configurationTagIds = configuration.tags?.map((tag) => tag.id);

        return (
            <ConfigurationRow
                arrived={configuration.id !== undefined && String(configuration.id) === arrivedConfigurationId}
                componentDefinitions={componentDefinitions}
                configuration={configuration}
                key={configuration.id}
                latestPublishedVersion={
                    configuration.integrationId !== undefined
                        ? latestPublishedVersions.get(configuration.integrationId)
                        : undefined
                }
                mcpWorkflowIds={mcpWorkflowIdsByConfigurationId.get(configuration.id!)}
                nested={nested}
                onOpenChange={(open) => handleOpenChange(configuration.id!, open)}
                open={openConfigurationIds.has(configuration.id!)}
                remainingTags={tags?.filter((tag) => !configurationTagIds?.includes(tag.id))}
                taskDispatcherDefinitions={taskDispatcherDefinitions}
            />
        );
    };

    const renderConfigurationRows = (): ReactNode => {
        if (!groupByIntegration) {
            return (
                <ul aria-label="Configurations">
                    {visibleConfigurations.map((configuration) => renderConfigurationRow(configuration, false))}
                </ul>
            );
        }

        return (
            <ul>
                {groupConfigurationsByIntegration(visibleConfigurations).map((integrationGroup) => (
                    <li
                        className="border-b border-stroke-neutral-secondary last:border-b-0"
                        key={integrationGroup.integrationId ?? 'none'}
                    >
                        <h3
                            className={LIST_GROUP_HEADER_CLASS_NAME}
                            style={{
                                viewTransitionName: `configuration-integration-${integrationGroup.integrationId ?? 'none'}`,
                            }}
                        >
                            <span className="flex min-w-0 items-center gap-2">
                                {integrationGroup.integrationIcon ? (
                                    <InlineSVG
                                        aria-hidden="true"
                                        className="size-4 flex-none"
                                        src={integrationGroup.integrationIcon}
                                    />
                                ) : (
                                    <Settings2Icon
                                        aria-hidden="true"
                                        className="size-4 flex-none text-content-neutral-secondary"
                                    />
                                )}

                                <span className="truncate text-sm font-semibold text-content-neutral-primary">
                                    {integrationGroup.integrationName}
                                </span>

                                <span className="text-xs text-content-neutral-secondary tabular-nums">
                                    {integrationGroup.configurations.length}
                                </span>
                            </span>
                        </h3>

                        <ul aria-label={integrationGroup.integrationName}>
                            {integrationGroup.configurations.map((configuration) =>
                                renderConfigurationRow(configuration, true)
                            )}
                        </ul>
                    </li>
                ))}
            </ul>
        );
    };

    let header = <ListHeaderSkeleton />;

    if (!listIsLoading && isFirstRun) {
        header = <Header centerTitle position="main" title="Configurations" />;
    } else if (!listIsLoading && configurations) {
        header = (
            <Header
                centerTitle
                position="main"
                right={
                    <div className="flex items-center gap-x-2">
                        {configurations.length > 0 && (
                            <ListToolbar
                                counts={statusCounts}
                                defaultSortDirections={DEFAULT_CONFIGURATION_SORT_DIRECTIONS}
                                filterLabels={CONFIGURATION_STATUS_FILTER_LABELS}
                                filters={CONFIGURATION_STATUS_FILTERS}
                                groupLabel="Group by integration"
                                grouped={groupByIntegration}
                                onFilterChange={handleStatusFilterChange}
                                onGroupedChange={handleGroupByIntegrationChange}
                                onSearchTextChange={handleSearchTextChange}
                                onSortChange={handleSortChange}
                                searchInputRef={searchInputRef}
                                searchLabel="Search configurations"
                                searchPlaceholder="Search configurations or integrations"
                                searchText={searchText}
                                sort={sort}
                                sortDirectionLabel={getConfigurationSortDirectionLabel}
                                sortKeyLabels={CONFIGURATION_SORT_KEY_LABELS}
                                sortKeys={CONFIGURATION_SORT_KEYS}
                                statusFilter={statusFilter}
                            />
                        )}

                        {canCreateConfiguration && (
                            <IntegrationInstanceConfigurationDialog
                                integrationInstanceConfiguration={
                                    {environmentId: currentEnvironmentId} as IntegrationInstanceConfiguration
                                }
                                triggerNode={<Button label="New Configuration" />}
                            />
                        )}
                    </div>
                }
                title={
                    <h1 className="flex items-baseline gap-2">
                        <span className="truncate font-semibold">{pageTitle}</span>

                        <span
                            aria-label={`${configurations.length} ${configurations.length === 1 ? 'configuration' : 'configurations'}`}
                            className="text-base font-medium text-content-neutral-secondary tabular-nums"
                        >
                            {configurations.length}
                        </span>
                    </h1>
                }
            />
        );
    }

    let content = <ConfigurationListSkeleton />;

    if (!listIsLoading && configurations && configurations.length > 0) {
        content = (
            <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
                <style>{LIST_VIEW_TRANSITION_CSS}</style>

                <WorkflowReadOnlyProvider value={{useGetComponentDefinitionsQuery}}>
                    <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                        {visibleConfigurations.length > 0 && (
                            <ConfigurationListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                        )}

                        {visibleConfigurations.length > 0 ? (
                            renderConfigurationRows()
                        ) : (
                            <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                                <p className="text-sm text-content-neutral-secondary">
                                    {listSearchText
                                        ? `No configurations match “${listSearchText.trim()}”.`
                                        : EMPTY_CONFIGURATION_STATUS_FILTER_MESSAGES[statusFilter]}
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

                    <IntegrationInstanceConfigurationWorkflowExecutionsSheet />
                </WorkflowReadOnlyProvider>
            </div>
        );
    } else if (!listIsLoading && hasSidebarFilter) {
        content = (
            <EmptyState
                description="Try a different filter."
                icon={<FilterXIcon />}
                title="No matching configurations"
            />
        );
    } else if (!listIsLoading) {
        content = <IntegrationInstanceConfigurationsEmptyState />;
    }

    return (
        <LayoutContainer
            header={header}
            leftSidebarBody={
                <>
                    <LeftSidebarFilterNav
                        items={(integrations ?? []).map((integration) => ({
                            current: currentIntegrationId === integration.id,
                            id: integration.id!,
                            name: integration.name ?? '',
                            toLink: `?integrationId=${integration.id}`,
                        }))}
                        leadItem={{
                            current: !hasSidebarFilter && !unifiedApiCategory,
                            name: 'All Integrations',
                        }}
                        loading={integrationsIsLoading}
                        title="Integrations"
                    />

                    <LeftSidebarFilterNav
                        emptyMessage="No defined tags."
                        icon={<TagIcon className="mr-1 size-4" />}
                        items={(tags ?? []).map((tag) => ({
                            current: currentTagId === tag.id,
                            id: tag.id!,
                            name: tag.name,
                            toLink: `?tagId=${tag.id}`,
                        }))}
                        loading={tagsIsLoading}
                        title="Tags"
                    />

                    {ff_743 && (
                        <LeftSidebarNav
                            body={UNIFIED_API_CATEGORIES.map((category) => (
                                <LeftSidebarNavItem
                                    item={{
                                        current: unifiedApiCategory === category.id,
                                        id: category.id,
                                        name: category.name,
                                    }}
                                    key={category.id}
                                    toLink={`?unifiedApiCategory=${category.id}`}
                                />
                            ))}
                            title="Unified API"
                        />
                    )}
                </>
            }
            leftSidebarHeader={<Header position="sidebar" title="Configurations" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[configurationsError, integrationsError, tagsError]} loading={false}>
                {content}
            </PageLoader>
        </LayoutContainer>
    );
};

export default IntegrationInstanceConfigurations2;

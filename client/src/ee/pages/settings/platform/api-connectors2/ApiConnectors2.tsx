import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import ApiConnectorEndpointDetailPanel from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel';
import useApiConnectorCreateMenu from '@/ee/pages/settings/platform/api-connectors/components/hooks/useApiConnectorCreateMenu';
import {API_CONNECTORS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable, {ListTableSkeleton} from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {parseListFilter} from '@/shared/components/list2/listSort';
import {useListControls} from '@/shared/components/list2/useListControls';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {ApiConnector, useApiConnectorsQuery} from '@/shared/middleware/graphql';
import {API_CONNECTORS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {ChevronDownIcon, FileUpIcon, Link2Icon, LinkIcon, PlusIcon} from 'lucide-react';
import {useMemo} from 'react';

import ApiConnectorListColumnHeader, {ApiConnectorSkeletonRow} from './components/ApiConnectorListColumnHeader';
import ApiConnectorRow2 from './components/ApiConnectorRow2';
import {
    API_CONNECTOR_ENABLED_FILTERS,
    API_CONNECTOR_ENABLED_FILTER_LABELS,
    API_CONNECTOR_ROW_GRID_CLASS_NAME,
    API_CONNECTOR_SORT_KEYS,
    API_CONNECTOR_SORT_KEY_LABELS,
    type ApiConnectorEnabledFilterType,
    DEFAULT_API_CONNECTOR_SORT,
    DEFAULT_API_CONNECTOR_SORT_DIRECTIONS,
    compareApiConnectors,
    getApiConnectorSortDirectionLabel,
    matchesApiConnectorEnabledFilter,
    matchesApiConnectorSearch,
} from './utils/apiConnectorList';

const EMPTY_API_CONNECTORS: ApiConnector[] = [];

interface NewApiConnectorMenuProps {
    align?: 'end' | 'start';
}

const NewApiConnectorMenu = ({align = 'end'}: NewApiConnectorMenuProps) => {
    const {handleMenuItemClick} = useApiConnectorCreateMenu();

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button>
                    New API Connector
                    <ChevronDownIcon />
                </Button>
            </DropdownMenuTrigger>

            <DropdownMenuContent align={align}>
                <DropdownMenuItem
                    icon={<PlusIcon />}
                    label="New API Connector"
                    onClick={() => handleMenuItemClick(`${API_CONNECTORS_SETTINGS_PATH}/new/manual`)}
                />

                <DropdownMenuItem
                    icon={<FileUpIcon />}
                    label="Import OpenAPI File"
                    onClick={() => handleMenuItemClick(`${API_CONNECTORS_SETTINGS_PATH}/new/import`)}
                />

                <DropdownMenuItem
                    icon={<LinkIcon />}
                    label="Create from Documentation URL"
                    onClick={() => handleMenuItemClick(`${API_CONNECTORS_SETTINGS_PATH}/new/ai`)}
                />
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

const ApiConnectors2 = () => {
    const {data, error, isLoading} = useApiConnectorsQuery();

    const apiConnectors: ApiConnector[] = data?.apiConnectors ?? EMPTY_API_CONNECTORS;

    const {searchParams, updateListSearchParams} = useListSearchParams(apiConnectors.length);

    const enabledFilter = parseListFilter<ApiConnectorEnabledFilterType>(
        searchParams.get('status'),
        API_CONNECTOR_ENABLED_FILTERS,
        'all'
    );

    const enabledFilteredApiConnectors = useMemo(
        () => apiConnectors.filter((apiConnector) => matchesApiConnectorEnabledFilter(apiConnector, enabledFilter)),
        [apiConnectors, enabledFilter]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems,
    } = useListControls({
        compareItems: compareApiConnectors,
        defaultSort: DEFAULT_API_CONNECTOR_SORT,
        defaultSortDirections: DEFAULT_API_CONNECTOR_SORT_DIRECTIONS,
        items: enabledFilteredApiConnectors,
        matchesSearch: matchesApiConnectorSearch,
        sortKeys: API_CONNECTOR_SORT_KEYS,
    });

    const enabledCounts = useMemo(
        () =>
            Object.fromEntries(
                API_CONNECTOR_ENABLED_FILTERS.map((filter) => [
                    filter,
                    apiConnectors.filter((apiConnector) => matchesApiConnectorEnabledFilter(apiConnector, filter))
                        .length,
                ])
            ) as Record<ApiConnectorEnabledFilterType, number>,
        [apiConnectors]
    );

    const isFirstRun = !isLoading && !error && apiConnectors.length === 0;
    const showList = !isLoading && !error && apiConnectors.length > 0;

    const handleEnabledFilterChange = (filter: ApiConnectorEnabledFilterType) =>
        updateListSearchParams({status: filter === 'all' ? undefined : filter});

    const handleClearSearch = () => {
        handleSearchTextChange('');

        updateListSearchParams({status: undefined});
    };

    let header = (
        <Header
            centerTitle
            description="Turn a REST API into a component."
            position="main"
            right={
                showList && (
                    <div className="flex items-center gap-2">
                        <ListToolbar
                            counts={enabledCounts}
                            defaultSortDirections={DEFAULT_API_CONNECTOR_SORT_DIRECTIONS}
                            filterLabels={API_CONNECTOR_ENABLED_FILTER_LABELS}
                            filters={API_CONNECTOR_ENABLED_FILTERS}
                            onFilterChange={handleEnabledFilterChange}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search API connectors"
                            searchPlaceholder="Search API connectors"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getApiConnectorSortDirectionLabel}
                            sortKeyLabels={API_CONNECTOR_SORT_KEY_LABELS}
                            sortKeys={API_CONNECTOR_SORT_KEYS}
                            statusFilter={enabledFilter}
                        />

                        <NewApiConnectorMenu />
                    </div>
                )
            }
            title={
                <ListPageTitle
                    count={showList ? enabledFilteredApiConnectors.length : undefined}
                    plural="API connectors"
                    singular="API connector"
                    title="API Connectors"
                />
            }
        />
    );

    if (isLoading) {
        header = <ListHeaderSkeleton />;
    }

    let content = null;

    if (isLoading) {
        content = (
            <ListTableSkeleton
                columnHeader={<ApiConnectorListColumnHeader />}
                label="Loading API connectors"
                renderSkeletonRow={() => <ApiConnectorSkeletonRow />}
                rowGridClassName={API_CONNECTOR_ROW_GRID_CLASS_NAME}
            />
        );
    } else if (isFirstRun) {
        content = (
            <EmptyState
                actions={<NewApiConnectorMenu align="start" />}
                description="Turn any REST API into a component from its OpenAPI specification, built by hand, imported from a file or generated by AI."
                docsLink={{href: API_CONNECTORS_DOCUMENTATION_URL, label: 'How API connectors work'}}
                icon={<Link2Icon />}
                title="No API Connectors"
            />
        );
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={<ApiConnectorListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />}
                itemCount={visibleItems.length}
                label="API connectors"
                listSearchText={listSearchText}
                onClearSearch={handleClearSearch}
                pluralLabel="API connectors"
            >
                {visibleItems.map((apiConnector) => (
                    <ApiConnectorRow2 apiConnector={apiConnector} key={apiConnector.id} />
                ))}
            </ListTable>
        );
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            <PageLoader errors={[error]} loading={false}>
                {content}
            </PageLoader>

            <ApiConnectorEndpointDetailPanel />
        </LayoutContainer>
    );
};

export default ApiConnectors2;

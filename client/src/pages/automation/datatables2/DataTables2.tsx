import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import CreateDataTableDialog from '@/pages/automation/datatables/components/CreateDataTableDialog';
import useDataTables from '@/pages/automation/datatables/components/hooks/useDataTables';
import {DATA_TABLES_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {
    SERVER_SORT_KEYS,
    type ServerListEntryI,
    getServerSortDirectionLabel,
    getServerSortKeyLabels,
} from '@/pages/automation/servers2/utils/serverStatus';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import StorageUsageBanner from '@/shared/components/StorageUsageBanner';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {DataTable, Tag, useDataTableStorageUsageQuery} from '@/shared/middleware/graphql';
import {FilterXIcon, Table2Icon} from 'lucide-react';
import {useMemo} from 'react';

import DataTableList2 from './components/DataTableList2';
import DataTableListSkeleton, {DATA_TABLE_COLUMNS_LABEL} from './components/DataTableListSkeleton';
import DataTables2LeftSidebarNav from './components/DataTables2LeftSidebarNav';

interface DataTableEntryI extends ServerListEntryI {
    table: DataTable;
}

const SORT_KEY_LABELS = getServerSortKeyLabels(DATA_TABLE_COLUMNS_LABEL);

const DataTables2 = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canCreateDataTable = useHasWorkspaceScope(currentWorkspaceId, 'DATA_TABLE_CREATE');

    const {allTags, error, filteredTables, isLoading, tables, tagId, tagsByTableData} = useDataTables();

    const {data: storageUsageData} = useDataTableStorageUsageQuery();

    const tableEntries = useMemo(
        () =>
            filteredTables.map((table): DataTableEntryI => ({
                enabled: true,
                id: table.id,
                lastModifiedDate: table.lastModifiedDate ? new Date(table.lastModifiedDate) : undefined,
                name: table.baseName,
                table,
                toolCount: table.columns?.length ?? 0,
            })),
        [filteredTables]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleServers,
    } = useServerList(tableEntries);

    const tagsByTableId = useMemo(
        () =>
            new Map(
                tagsByTableData.map((entry) => [
                    String(entry.tableId),
                    (entry.tags ?? []).filter((tag): tag is Tag => tag != null),
                ])
            ),
        [tagsByTableData]
    );

    const storageUsage = storageUsageData?.dataTableStorageUsage;

    const hasTagFilter = !!tagId;
    const isFirstRun = !isLoading && !error && !hasTagFilter && tables.length === 0;
    const showList = !isLoading && filteredTables.length > 0;

    const pageTitle = useMemo(() => {
        if (!tagId) {
            return 'All data tables';
        }

        const tagName = allTags.find((tag) => tag.id === tagId)?.name;

        return tagName ? `Tagged “${tagName}”` : 'Tagged';
    }, [allTags, tagId]);

    return (
        <LayoutContainer
            header={
                isLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="Data Tables" />
                ) : (
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            <div className="flex items-center gap-2">
                                {showList && (
                                    <ListToolbar
                                        counts={{all: filteredTables.length}}
                                        defaultSortDirections={{modified: 'desc', name: 'asc', tools: 'desc'}}
                                        filterLabels={{all: 'All'}}
                                        filters={['all']}
                                        onFilterChange={() => undefined}
                                        onSearchTextChange={handleSearchTextChange}
                                        onSortChange={handleSortChange}
                                        searchInputRef={searchInputRef}
                                        searchLabel="Search data tables"
                                        searchPlaceholder="Search data tables"
                                        searchText={searchText}
                                        sort={sort}
                                        sortDirectionLabel={getServerSortDirectionLabel}
                                        sortKeyLabels={SORT_KEY_LABELS}
                                        sortKeys={SERVER_SORT_KEYS}
                                        statusFilter="all"
                                    />
                                )}

                                {canCreateDataTable && (
                                    <CreateDataTableDialog
                                        claimsCreateIntent={true}
                                        trigger={<Button>New Table</Button>}
                                    />
                                )}
                            </div>
                        }
                        title={
                            <h1 className="flex items-baseline gap-2">
                                <span className="truncate font-semibold">{pageTitle}</span>

                                <span
                                    aria-label={`${filteredTables.length} ${filteredTables.length === 1 ? 'data table' : 'data tables'}`}
                                    className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                >
                                    {filteredTables.length}
                                </span>
                            </h1>
                        }
                    />
                )
            }
            leftSidebarBody={<DataTables2LeftSidebarNav />}
            leftSidebarHeader={<Header position="sidebar" title="Data Tables" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error]} loading={false}>
                {storageUsage && !isLoading && (
                    <StorageUsageBanner
                        label="Data table"
                        limitBytes={storageUsage.limitBytes}
                        percentage={storageUsage.percentage}
                        unlimited={storageUsage.unlimited}
                        usedBytes={storageUsage.usedBytes}
                    />
                )}

                {isLoading ? (
                    <DataTableListSkeleton />
                ) : showList ? (
                    <DataTableList2
                        allTags={allTags}
                        listSearchText={listSearchText}
                        onClearSearch={() => handleSearchTextChange('')}
                        onColumnSortClick={handleColumnSortClick}
                        sort={sort}
                        tables={visibleServers.map((entry) => entry.table)}
                        tagsByTableId={tagsByTableId}
                    />
                ) : hasTagFilter ? (
                    <EmptyState
                        description="Try a different tag."
                        icon={<FilterXIcon />}
                        title="No matching data tables"
                    />
                ) : (
                    <EmptyState
                        actions={
                            canCreateDataTable && (
                                <CreateDataTableDialog
                                    claimsCreateIntent={true}
                                    trigger={<Button>Create Table</Button>}
                                />
                            )
                        }
                        description="A data table stores structured rows inside ByteChef, like lookup values, settings or records your workflows have already handled. Workflows can read and write it with no external database to set up."
                        docsLink={{href: DATA_TABLES_DOCUMENTATION_URL, label: 'How data tables work'}}
                        icon={<Table2Icon />}
                        title="Create your first data table"
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default DataTables2;

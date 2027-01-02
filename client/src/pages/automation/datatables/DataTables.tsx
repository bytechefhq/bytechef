import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import CreateDataTableDialog from '@/pages/automation/datatables/components/CreateDataTableDialog';
import DataTableFileUsage from '@/pages/automation/datatables/components/DataTableFileUsage';
import DataTableList from '@/pages/automation/datatables/components/DataTableList';
import DataTablesFilterTitle from '@/pages/automation/datatables/components/DataTablesFilterTitle';
import DataTablesLeftSidebarNav from '@/pages/automation/datatables/components/DataTablesLeftSidebarNav';
import useDataTables from '@/pages/automation/datatables/components/hooks/useDataTables';
import {DATA_TABLES_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import StorageUsageBanner from '@/shared/components/StorageUsageBanner';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useDataTableStorageUsageQuery} from '@/shared/middleware/graphql';
import {Table2Icon} from 'lucide-react';

const DataTables = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {allTags, error, filteredTables, isLoading, tables, tagId, tagsByTableData} = useDataTables();
    const canCreateDataTable = useHasWorkspaceScope(currentWorkspaceId, 'DATA_TABLE_CREATE');

    const initialLoadComplete = useInitialLoadComplete(isLoading);

    const {data: storageUsageData} = useDataTableStorageUsageQuery();

    const isFirstRun = !isLoading && !tagId && tables.length === 0;

    const storageUsage = storageUsageData?.dataTableStorageUsage;

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    position="main"
                    right={
                        tables.length > 0 &&
                        canCreateDataTable && (
                            <CreateDataTableDialog claimsCreateIntent={true} trigger={<Button>New Table</Button>} />
                        )
                    }
                    title={
                        tables.length > 0 ? (
                            <DataTablesFilterTitle allTags={allTags} tagsByTableData={tagsByTableData} />
                        ) : (
                            isFirstRun && 'Data Tables'
                        )
                    }
                />
            }
            leftSidebarBody={<DataTablesLeftSidebarNav />}
            leftSidebarHeader={<Header position="sidebar" title="Data Tables" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error]} loading={isLoading}>
                <div className="flex size-full flex-col">
                    {storageUsage && (
                        <StorageUsageBanner
                            label="Data table"
                            limitBytes={storageUsage.limitBytes}
                            percentage={storageUsage.percentage}
                            unlimited={storageUsage.unlimited}
                            usedBytes={storageUsage.usedBytes}
                        />
                    )}

                    <DataTableFileUsage />

                    {filteredTables.length > 0 ? (
                        <DataTableList
                            allTags={allTags}
                            dataTables={filteredTables}
                            tagsByTableData={tagsByTableData}
                        />
                    ) : tagId ? (
                        <EmptyList
                            className="my-auto"
                            icon={<Table2Icon className="size-24 text-stroke-neutral-tertiary" />}
                            message="No data tables match the selected tag."
                            title="No Matching Tables"
                        />
                    ) : (
                        <EmptyState
                            actions={
                                canCreateDataTable ? (
                                    <CreateDataTableDialog
                                        claimsCreateIntent={true}
                                        trigger={<Button>Create Table</Button>}
                                    />
                                ) : undefined
                            }
                            description="A data table stores structured rows inside ByteChef, like lookup values, settings or records your workflows have already handled. Workflows can read and write it with no external database to set up."
                            docsLink={{href: DATA_TABLES_DOCUMENTATION_URL, label: 'How data tables work'}}
                            icon={<Table2Icon />}
                            title="Create your first data table"
                        />
                    )}
                </div>
            </PageLoader>
        </LayoutContainer>
    );
};

export default DataTables;

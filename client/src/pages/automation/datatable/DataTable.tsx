import Button from '@/components/Button/Button';
import CreateDataTableDialog from '@/pages/automation/datatables/components/CreateDataTableDialog';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useOnEnvironmentChange} from '@/shared/hooks/useOnEnvironmentChange';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useQueryClient} from '@tanstack/react-query';
import {Plus} from 'lucide-react';
import {useEffect} from 'react';
import {useNavigate, useParams} from 'react-router-dom';

import AddDataTableColumnDialog from './components/AddDataTableColumnDialog';
import DataTableGrid from './components/DataTableGrid';
import DataTableHeader from './components/DataTableHeader';
import DataTableLeftSidebar from './components/DataTableLeftSidebar';
import DeleteDataTableAlertDialog from './components/DeleteDataTableAlertDialog';
import DeleteDataTableColumnDialog from './components/DeleteDataTableColumnDialog';
import DeleteDataTableRowsDialog from './components/DeleteDataTableRowsDialog';
import ImportDataTableCsvDialog from './components/ImportDataTableCsvDialog';
import RenameDataTableColumnDialog from './components/RenameDataTableColumnDialog';
import RenameDataTableDialog from './components/RenameDataTableDialog';
import useDataTablesListPath from './hooks/useDataTablesListPath';

const DataTable = () => {
    const {id} = useParams<{id: string}>();
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const navigate = useNavigate();
    const listPath = useDataTablesListPath();

    const canCreateDataTable = useHasWorkspaceScope(currentWorkspaceId, 'DATA_TABLE_CREATE');

    useOnEnvironmentChange(() => void navigate(listPath, {replace: true}));

    const queryClient = useQueryClient();

    useEffect(() => {
        return registerPostTurn(Source.DATA_TABLE, () => {
            void queryClient.invalidateQueries({queryKey: ['dataTables']});
            void queryClient.invalidateQueries({queryKey: ['dataTableRowsPage']});
        });
    }, [queryClient, registerPostTurn]);

    return (
        <LayoutContainer
            header={<DataTableHeader />}
            leftSidebarBody={<DataTableLeftSidebar currentId={id} />}
            leftSidebarHeader={
                <Header
                    position="sidebar"
                    right={
                        canCreateDataTable && (
                            <CreateDataTableDialog
                                trigger={
                                    <Button
                                        aria-label="Create table"
                                        className="hover:bg-surface-neutral-secondary-hover dark:hover:bg-surface-neutral-secondary-hover"
                                        icon={<Plus className="h-4 w-4" />}
                                        size="icon"
                                        variant="ghost"
                                    />
                                }
                            />
                        )
                    }
                    title="Data Tables"
                />
            }
            leftSidebarWidth="64"
        >
            <DataTableGrid tableId={id} />

            <ImportDataTableCsvDialog />

            <AddDataTableColumnDialog />

            <RenameDataTableColumnDialog />

            <DeleteDataTableColumnDialog />

            <DeleteDataTableRowsDialog />

            <RenameDataTableDialog />

            <DeleteDataTableAlertDialog />
        </LayoutContainer>
    );
};

export default DataTable;

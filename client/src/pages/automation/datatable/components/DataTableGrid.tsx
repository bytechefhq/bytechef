import PageLoader from '@/components/PageLoader';
import {DataGrid} from 'react-data-grid';

import 'react-data-grid/lib/styles.css';

import '../DataTable.css';
import {useDataTable} from '../hooks/useDataTable';
import {useSelectedRowsStore} from '../stores/useSelectedRowsStore';

interface DataTableGridProps {
    className?: string;
    tableId: string | undefined;
}

const DataTableGrid = ({className, tableId}: DataTableGridProps) => {
    const {selectedRows} = useSelectedRowsStore();

    const {
        gridColumns,
        gridContainerRef,
        gridRowsWithAdd,
        handleActivePositionChange,
        handleCellClick,
        handleCellKeyDown,
        handleGridScroll,
        handleRowsChange,
        handleSelectedRowsChange,
        rowsError,
        rowsLoading,
        tablesError,
        tablesLoading,
    } = useDataTable({tableId});

    return (
        <PageLoader errors={[tablesError, rowsError]} loading={tablesLoading || rowsLoading}>
            <div className={className ?? 'grid p-4 pt-0'} ref={gridContainerRef}>
                <DataGrid
                    aria-description="Data Table"
                    bottomSummaryRows={[{}]}
                    columns={gridColumns}
                    onActivePositionChange={handleActivePositionChange}
                    onCellClick={handleCellClick}
                    onCellKeyDown={handleCellKeyDown}
                    onRowsChange={handleRowsChange}
                    onScroll={handleGridScroll}
                    onSelectedRowsChange={handleSelectedRowsChange}
                    rowClass={(row) => (row.id === '-1' ? 'cursor-pointer' : undefined)}
                    rowKeyGetter={(row) => row.id}
                    rows={gridRowsWithAdd}
                    selectedRows={selectedRows}
                    style={{blockSize: '100%'}}
                />
            </div>
        </PageLoader>
    );
};

export default DataTableGrid;

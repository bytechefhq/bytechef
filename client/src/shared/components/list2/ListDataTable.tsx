import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {
    type ColumnDef,
    type Row,
    type RowData,
    type Table,
    flexRender,
    rowExpandingFeature,
    tableFeatures,
    useTable,
} from '@tanstack/react-table';
import {twMerge} from 'tailwind-merge';

import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
} from './ListTable';

export const listDataTableFeatures = tableFeatures({rowExpandingFeature});

export type ListDataTableFeaturesType = typeof listDataTableFeatures;

export type ListDataTableType<TData extends RowData> = Table<ListDataTableFeaturesType, TData>;

type ListDataTableRowType<TData extends RowData> = Row<ListDataTableFeaturesType, TData>;

export type ListDataTableColumnsType<TData extends RowData> = ReadonlyArray<
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    ColumnDef<ListDataTableFeaturesType, TData, any>
>;

interface UseListDataTableProps<TData extends RowData> {
    columns: ListDataTableColumnsType<TData>;
    data: TData[];
    getRowId: (row: TData, index: number, parent?: ListDataTableRowType<TData>) => string;
    getSubRows?: (row: TData) => TData[] | undefined;
}

export const useListDataTable = <TData extends RowData>({
    columns,
    data,
    getRowId,
    getSubRows,
}: UseListDataTableProps<TData>): ListDataTableType<TData> =>
    useTable({
        columns,
        data,
        features: listDataTableFeatures,
        getRowId,
        getSubRows,
    });

interface ListDataTableLayoutProps {
    areaClassNames: Record<string, string>;
    gridClassName: string;
}

interface ListDataTableHeaderProps<TData extends RowData> extends ListDataTableLayoutProps {
    table: ListDataTableType<TData>;
}

export const ListDataTableHeader = <TData extends RowData>({
    areaClassNames,
    gridClassName,
    table,
}: ListDataTableHeaderProps<TData>) => (
    <div className={twMerge(gridClassName, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
        {table.getHeaderGroups()[0]?.headers.map((header) =>
            header.isPlaceholder || !header.column.columnDef.header ? null : (
                <span
                    className={twMerge(areaClassNames[header.column.id], LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
                    key={header.id}
                >
                    {flexRender(header.column.columnDef.header, header.getContext())}
                </span>
            )
        )}
    </div>
);

interface ListDataTableRowsProps<TData extends RowData> extends ListDataTableLayoutProps {
    getSubRowsLabel?: (row: TData) => string;
    onRowSelect: (row: TData) => void;
    table: ListDataTableType<TData>;
}

interface ListDataTableRowProps<TData extends RowData> extends Omit<ListDataTableRowsProps<TData>, 'table'> {
    row: ListDataTableRowType<TData>;
}

const ListDataTableRow = <TData extends RowData>({
    areaClassNames,
    getSubRowsLabel,
    gridClassName,
    onRowSelect,
    row,
}: ListDataTableRowProps<TData>) => (
    <li className={LIST_ROW_CLASS_NAME}>
        <div
            className={twMerge(gridClassName, LIST_ROW_CONTENT_CLASS_NAME, LIST_ROW_HOVER_CLASS_NAME)}
            onClick={(event) => {
                if (isCollapsibleRowClick(event)) {
                    onRowSelect(row.original);
                }
            }}
            role="presentation"
        >
            {row.getAllCells().map((cell) => (
                <div className={areaClassNames[cell.column.id]} key={cell.id}>
                    {flexRender(cell.column.columnDef.cell, cell.getContext())}
                </div>
            ))}
        </div>

        {row.getIsExpanded() && row.subRows.length > 0 && (
            <ul
                aria-label={getSubRowsLabel?.(row.original)}
                className="ml-6 border-t border-l border-stroke-neutral-secondary bg-surface-neutral-secondary/40"
            >
                {row.subRows.map((subRow) => (
                    <ListDataTableRow
                        areaClassNames={areaClassNames}
                        getSubRowsLabel={getSubRowsLabel}
                        gridClassName={gridClassName}
                        key={subRow.id}
                        onRowSelect={onRowSelect}
                        row={subRow}
                    />
                ))}
            </ul>
        )}
    </li>
);

export const ListDataTableRows = <TData extends RowData>({table, ...rowProps}: ListDataTableRowsProps<TData>) => (
    <>
        {table.getRowModel().rows.map((row) => (
            <ListDataTableRow key={row.id} row={row} {...rowProps} />
        ))}
    </>
);

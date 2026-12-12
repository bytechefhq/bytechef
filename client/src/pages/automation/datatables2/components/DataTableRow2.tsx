import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import DataTableListItemDropdownMenu from '@/pages/automation/datatables/components/DataTableListItemDropdownMenu';
import DataTableListItemTagList from '@/pages/automation/datatables/components/DataTableListItemTagList';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {DataTable, Tag} from '@/shared/middleware/graphql';
import {format} from 'date-fns';
import {Link, useNavigate} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import {DATA_TABLE_ROW_AREA_CLASS_NAMES, DATA_TABLE_ROW_GRID_CLASS_NAME} from './dataTableRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]', 'textarea'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface DataTableRow2Props {
    remainingTags: Tag[];
    table: DataTable;
    tags: Tag[];
}

const DataTableRow2 = ({remainingTags, table, tags}: DataTableRow2Props) => {
    const navigate = useNavigate();

    const tablePath = `/automation/datatables/${table.id}`;

    const columnCount = table.columns?.length ?? 0;

    const date = table.lastModifiedDate ? new Date(table.lastModifiedDate) : undefined;

    const nameLink = (
        <Link
            className="min-w-0 truncate rounded-sm text-sm font-medium underline-offset-4 group-hover/list-row:underline focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
            to={tablePath}
        >
            {table.baseName}
        </Link>
    );

    return (
        <li
            className="group/list-row border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-table-id={table.id}
            style={{viewTransitionName: `data-table-${table.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <div
                className={twMerge(
                    DATA_TABLE_ROW_GRID_CLASS_NAME,
                    'min-h-12 cursor-pointer py-2 transition-colors hover:bg-surface-neutral-primary-hover @4xl/list2:py-1.5'
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        void navigate(tablePath);
                    }
                }}
                role="presentation"
            >
                <div className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 items-center gap-2')}>
                    {table.description ? (
                        <Tooltip>
                            <TooltipTrigger asChild>{nameLink}</TooltipTrigger>

                            <TooltipContent>{table.description}</TooltipContent>
                        </Tooltip>
                    ) : (
                        nameLink
                    )}
                </div>

                <div
                    className={twMerge(
                        DATA_TABLE_ROW_AREA_CLASS_NAMES.columns,
                        'truncate text-sm text-content-neutral-secondary tabular-nums'
                    )}
                >
                    {`${columnCount} ${columnCount === 1 ? 'column' : 'columns'}`}
                </div>

                <div className={DATA_TABLE_ROW_AREA_CLASS_NAMES.tags} data-interactive>
                    <DataTableListItemTagList datatableId={table.id} remainingTags={remainingTags} tags={tags} />
                </div>

                <div className={DATA_TABLE_ROW_AREA_CLASS_NAMES.date}>
                    {date ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span
                                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                    data-interactive
                                >
                                    <span className="sr-only">Modified </span>

                                    {format(date, DATE_FORMAT)}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Modified ${format(date, DATE_TIME_FORMAT)}`}</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">—</span>
                    )}
                </div>

                <div className={DATA_TABLE_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    <DataTableListItemDropdownMenu
                        baseName={table.baseName}
                        dataTableId={table.id}
                        targetListPath="/automation/datatables2"
                    />
                </div>
            </div>
        </li>
    );
};

export default DataTableRow2;

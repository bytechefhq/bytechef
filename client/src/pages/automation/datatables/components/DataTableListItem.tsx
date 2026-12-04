import DataTableListItemDropdownMenu from '@/pages/automation/datatables/components/DataTableListItemDropdownMenu';
import DataTableListItemTagList from '@/pages/automation/datatables/components/DataTableListItemTagList';
import DataTableListItemTooltip from '@/pages/automation/datatables/components/DataTableListItemTooltip';
import useDataTableListItem from '@/pages/automation/datatables/components/hooks/useDataTableListItem';
import {DataTable, Tag} from '@/shared/middleware/graphql';
import {handleActivationKeyDown} from '@/shared/util/keyboard-utils';

interface DataTableListItemProps {
    table: DataTable;
    tags: Tag[];
    remainingTags?: Tag[];
}

const DataTableListItem = ({remainingTags, table, tags}: DataTableListItemProps) => {
    const {columnCountLabel, handleDataTableListItemTagListClick, handleRowClick} = useDataTableListItem({table});

    return (
        <div
            className="group group/row mb-2 flex w-full cursor-pointer items-center justify-between rounded border border-border/50 px-3 hover:bg-surface-neutral-primary-hover"
            onClick={handleRowClick}
            onKeyDown={handleActivationKeyDown}
            role="button"
            tabIndex={0}
        >
            <div className="flex flex-1 items-center py-1">
                <div className="flex-1">
                    <div className="flex items-center gap-2">
                        <span className="text-base font-semibold underline-offset-4 group-hover/row:text-content-brand-primary group-hover/row:underline">
                            {table.baseName}
                        </span>
                    </div>

                    <div className="relative mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                        <div className="flex items-center gap-3">
                            <div className="text-xs font-semibold text-muted-foreground">{columnCountLabel}</div>

                            <div onClick={handleDataTableListItemTagListClick} role="presentation">
                                <DataTableListItemTagList
                                    datatableId={table.id}
                                    remainingTags={remainingTags}
                                    tags={tags}
                                />
                            </div>
                        </div>
                    </div>
                </div>

                <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                    <DataTableListItemTooltip lastModifiedDate={table.lastModifiedDate} />

                    <div onClick={handleDataTableListItemTagListClick} role="presentation">
                        <DataTableListItemDropdownMenu baseName={table.baseName} dataTableId={table.id} />
                    </div>
                </div>
            </div>
        </div>
    );
};

export default DataTableListItem;

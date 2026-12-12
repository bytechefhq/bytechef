import Button from '@/components/Button/Button';
import DeleteDataTableAlertDialog from '@/pages/automation/datatable/components/DeleteDataTableAlertDialog';
import DuplicateDataTableDialog from '@/pages/automation/datatables/components/DuplicateDataTableDialog';
import RenameDataTableDialog from '@/pages/automation/datatables/components/RenameDataTableDialog';
import {type ServerSortKeyType} from '@/pages/automation/servers2/utils/serverStatus';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {DataTable, Tag} from '@/shared/middleware/graphql';
import {twMerge} from 'tailwind-merge';

import {DataTableListColumnHeader} from './DataTableListSkeleton';
import DataTableRow2 from './DataTableRow2';

interface DataTableList2Props {
    allTags: Tag[];
    listSearchText: string;
    onClearSearch: () => void;
    onColumnSortClick: (key: ServerSortKeyType) => void;
    sort: ListSortI<ServerSortKeyType>;
    tables: DataTable[];
    tagsByTableId: Map<string, Tag[]>;
}

const DataTableList2 = ({
    allTags,
    listSearchText,
    onClearSearch,
    onColumnSortClick,
    sort,
    tables,
    tagsByTableId,
}: DataTableList2Props) => (
    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
        <style>{LIST_VIEW_TRANSITION_CSS}</style>

        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            {tables.length > 0 ? (
                <>
                    <DataTableListColumnHeader onColumnSortClick={onColumnSortClick} sort={sort} />

                    <ul aria-label="Data tables" role="list">
                        {tables.map((table) => {
                            const tags = tagsByTableId.get(table.id) ?? [];

                            const tagIds = new Set(tags.map((tag) => tag.id));

                            return (
                                <DataTableRow2
                                    key={table.id}
                                    remainingTags={allTags.filter((tag) => !tagIds.has(tag.id))}
                                    table={table}
                                    tags={tags}
                                />
                            );
                        })}
                    </ul>
                </>
            ) : (
                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                    <p className="text-sm text-content-neutral-secondary">
                        {`No data tables match “${listSearchText.trim()}”.`}
                    </p>

                    <Button label="Clear search" onClick={onClearSearch} size="sm" variant="outline" />
                </div>
            )}
        </div>

        <DeleteDataTableAlertDialog />

        <DuplicateDataTableDialog />

        <RenameDataTableDialog />
    </div>
);

export default DataTableList2;

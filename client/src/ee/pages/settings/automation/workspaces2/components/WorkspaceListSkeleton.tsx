import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    ListSkeletonText,
    ListTableSkeleton,
} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_WORKSPACE_SORT_DIRECTIONS,
    WORKSPACE_ROW_AREA_CLASS_NAMES,
    WORKSPACE_ROW_GRID_CLASS_NAME,
    WORKSPACE_SORT_KEY_LABELS,
    type WorkspaceSortKeyType,
    getWorkspaceSortDirectionLabel,
} from './workspaceRowGrid';

interface WorkspaceListColumnHeaderProps {
    onColumnSortClick?: (key: WorkspaceSortKeyType) => void;
    sort?: ListSortI<WorkspaceSortKeyType>;
}

export const WorkspaceListColumnHeader = ({onColumnSortClick, sort}: WorkspaceListColumnHeaderProps) => {
    const renderSortableColumn = (key: WorkspaceSortKeyType) => {
        const label = WORKSPACE_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<WorkspaceSortKeyType>
                defaultDirection={DEFAULT_WORKSPACE_SORT_DIRECTIONS[key]}
                directionLabel={getWorkspaceSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(WORKSPACE_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={twMerge(WORKSPACE_ROW_AREA_CLASS_NAMES.name, 'justify-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={WORKSPACE_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('created')}</span>

            <span className={WORKSPACE_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const WorkspaceListSkeleton = () => (
    <ListTableSkeleton
        columnHeader={<WorkspaceListColumnHeader />}
        label="Loading workspaces"
        renderSkeletonRow={() => (
            <>
                <div className={twMerge(WORKSPACE_ROW_AREA_CLASS_NAMES.name, 'gap-1')}>
                    <ListSkeletonText className="w-40" />

                    <ListSkeletonText className="h-3 w-72" />
                </div>

                <ListSkeletonText className={twMerge(WORKSPACE_ROW_AREA_CLASS_NAMES.date, 'w-20')} />

                <span className={twMerge(WORKSPACE_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
            </>
        )}
        rowGridClassName={WORKSPACE_ROW_GRID_CLASS_NAME}
    />
);

export default WorkspaceListSkeleton;

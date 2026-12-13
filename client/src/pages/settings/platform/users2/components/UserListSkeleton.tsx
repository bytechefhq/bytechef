import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    ListSkeletonText,
    ListTableSkeleton,
} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_USER_SORT_DIRECTIONS,
    USER_ROW_AREA_CLASS_NAMES,
    USER_ROW_GRID_CLASS_NAME,
    USER_SORT_KEY_LABELS,
    type UserSortKeyType,
    getUserSortDirectionLabel,
} from './userRowGrid';

interface UserListColumnHeaderProps {
    onColumnSortClick?: (key: UserSortKeyType) => void;
    sort?: ListSortI<UserSortKeyType>;
}

export const UserListColumnHeader = ({onColumnSortClick, sort}: UserListColumnHeaderProps) => {
    const renderSortableColumn = (key: UserSortKeyType) => {
        const label = USER_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<UserSortKeyType>
                defaultDirection={DEFAULT_USER_SORT_DIRECTIONS[key]}
                directionLabel={getUserSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(USER_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={twMerge(USER_ROW_AREA_CLASS_NAMES.name, 'flex-row items-center gap-3')}>
                {renderSortableColumn('name')}

                <span aria-hidden="true" className="text-content-neutral-secondary">
                    /
                </span>

                {renderSortableColumn('email')}
            </span>

            <span className={twMerge(USER_ROW_AREA_CLASS_NAMES.external, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                External ID
            </span>

            <span className={USER_ROW_AREA_CLASS_NAMES.role}>{renderSortableColumn('role')}</span>

            <span className={twMerge(USER_ROW_AREA_CLASS_NAMES.status, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Status
            </span>

            <span className={USER_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const UserListSkeleton = () => (
    <ListTableSkeleton
        columnHeader={<UserListColumnHeader />}
        label="Loading users"
        renderSkeletonRow={() => (
            <>
                <div className={twMerge(USER_ROW_AREA_CLASS_NAMES.name, 'gap-1')}>
                    <ListSkeletonText className="w-36" />

                    <ListSkeletonText className="w-48" />
                </div>

                <ListSkeletonText className={twMerge(USER_ROW_AREA_CLASS_NAMES.external, 'w-28')} />

                <ListSkeletonText className={twMerge(USER_ROW_AREA_CLASS_NAMES.role, 'w-16')} />

                <Skeleton className={twMerge(USER_ROW_AREA_CLASS_NAMES.status, 'h-5 w-14 rounded-full')} />

                <span className={twMerge(USER_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
            </>
        )}
        rowGridClassName={USER_ROW_GRID_CLASS_NAME}
    />
);

export default UserListSkeleton;

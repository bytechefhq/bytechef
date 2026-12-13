import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    ListSkeletonText,
    ListTableSkeleton,
} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS,
    REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES,
    REGISTERED_CLIENT_ROW_GRID_CLASS_NAME,
    REGISTERED_CLIENT_SORT_KEY_LABELS,
    type RegisteredClientSortKeyType,
    getRegisteredClientSortDirectionLabel,
} from '../utils/registeredClientList';

interface RegisteredClientListColumnHeaderProps {
    onColumnSortClick?: (key: RegisteredClientSortKeyType) => void;
    sort?: ListSortI<RegisteredClientSortKeyType>;
}

export const RegisteredClientListColumnHeader = ({onColumnSortClick, sort}: RegisteredClientListColumnHeaderProps) => {
    const renderSortableColumn = (key: RegisteredClientSortKeyType) => {
        const label = REGISTERED_CLIENT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<RegisteredClientSortKeyType>
                defaultDirection={DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS[key]}
                directionLabel={getRegisteredClientSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(REGISTERED_CLIENT_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.expand} />

            <span className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.name}>{renderSortableColumn('name')}</span>

            <span
                className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.clientId, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            >
                Client ID
            </span>

            <span
                className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.scopes, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            >
                Scopes
            </span>

            <span className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.issued}>{renderSortableColumn('issued')}</span>

            <span className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.grants}>{renderSortableColumn('grants')}</span>

            <span className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const RegisteredClientListSkeleton = () => (
    <ListTableSkeleton
        columnHeader={<RegisteredClientListColumnHeader />}
        label="Loading OAuth2 clients"
        renderSkeletonRow={() => (
            <>
                <span className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.expand, 'size-6')} />

                <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.name, 'w-40')} />

                <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.clientId, 'w-32')} />

                <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.scopes, 'w-24')} />

                <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.issued, 'w-20')} />

                <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.grants, 'w-14')} />

                <span className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
            </>
        )}
        rowGridClassName={REGISTERED_CLIENT_ROW_GRID_CLASS_NAME}
    />
);

export default RegisteredClientListSkeleton;

import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME, ListSkeletonText} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_IDENTITY_PROVIDER_SORT_DIRECTIONS,
    IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES,
    IDENTITY_PROVIDER_ROW_GRID_CLASS_NAME,
    IDENTITY_PROVIDER_SORT_KEY_LABELS,
    type IdentityProviderSortKeyType,
    getIdentityProviderSortDirectionLabel,
} from '../utils/identityProviderList';

interface IdentityProviderListColumnHeaderProps {
    onColumnSortClick?: (key: IdentityProviderSortKeyType) => void;
    sort?: ListSortI<IdentityProviderSortKeyType>;
}

const IdentityProviderListColumnHeader = ({onColumnSortClick, sort}: IdentityProviderListColumnHeaderProps) => {
    const renderHeaderCell = (key: IdentityProviderSortKeyType) =>
        onColumnSortClick && sort ? (
            <ListColumnSortButton<IdentityProviderSortKeyType>
                defaultDirection={DEFAULT_IDENTITY_PROVIDER_SORT_DIRECTIONS[key]}
                directionLabel={getIdentityProviderSortDirectionLabel}
                label={IDENTITY_PROVIDER_SORT_KEY_LABELS[key]}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        ) : (
            <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{IDENTITY_PROVIDER_SORT_KEY_LABELS[key]}</span>
        );

    return (
        <div className={twMerge(IDENTITY_PROVIDER_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.name}>{renderHeaderCell('name')}</span>

            <span className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.type}>{renderHeaderCell('type')}</span>

            <span className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.uri, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Issuer / Metadata URI
            </span>

            <span
                className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.domains, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            >
                Domains
            </span>

            <span
                className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.status, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            >
                Status
            </span>

            <span className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.modified}>{renderHeaderCell('modified')}</span>

            <span className={IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

export const IdentityProviderSkeletonRow = () => (
    <>
        <ListSkeletonText className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.name, 'w-36')} />

        <Skeleton className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.type, 'h-5 w-12 rounded-full')} />

        <ListSkeletonText className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.uri, 'w-48')} />

        <Skeleton className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.domains, 'h-5 w-24 rounded-full')} />

        <Skeleton className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.status, 'h-5 w-16 rounded-full')} />

        <ListSkeletonText className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.modified, 'w-20')} />

        <span className={twMerge(IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
    </>
);

export default IdentityProviderListColumnHeader;

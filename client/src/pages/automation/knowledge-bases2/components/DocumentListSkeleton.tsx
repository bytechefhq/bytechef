import {Skeleton} from '@/components/ui/skeleton';
import {DEFAULT_SERVER_SORT_DIRECTIONS, type ServerSortKeyType} from '@/pages/automation/servers2/utils/serverStatus';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    DOCUMENT_ROW_AREA_CLASS_NAMES,
    DOCUMENT_ROW_GRID_CLASS_NAME,
    DOCUMENT_SORT_KEY_LABELS,
    getDocumentSortDirectionLabel,
} from './documentRowGrid';

const SKELETON_ROW_COUNT = 8;

interface DocumentListColumnHeaderProps {
    onColumnSortClick?: (key: ServerSortKeyType) => void;
    sort?: ListSortI<ServerSortKeyType>;
}

export const DocumentListColumnHeader = ({onColumnSortClick, sort}: DocumentListColumnHeaderProps) => {
    const renderSortableColumn = (key: ServerSortKeyType) => {
        const label = DOCUMENT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<ServerSortKeyType>
                defaultDirection={DEFAULT_SERVER_SORT_DIRECTIONS[key]}
                directionLabel={getDocumentSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div
            className={twMerge(
                DOCUMENT_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={DOCUMENT_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.chunks, 'flex items-center')}>
                {renderSortableColumn('tools')}
            </span>

            <span className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.tags, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Tags
            </span>

            <span className={DOCUMENT_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={DOCUMENT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const DocumentListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading documents"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <DocumentListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(DOCUMENT_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <span className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.expand, 'size-6')} />

                        <Skeleton className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-56')} />

                        <Skeleton className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.chunks, 'my-0.5 h-4 w-16')} />

                        <Skeleton className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-14 rounded-full')} />

                        <Skeleton className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.date, 'my-0.5 h-4 w-20')} />

                        <span className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default DocumentListSkeleton;

import {Skeleton} from '@/components/ui/skeleton';
import {DEFAULT_SERVER_SORT_DIRECTIONS, type ServerSortKeyType} from '@/pages/automation/servers2/utils/serverStatus';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES,
    KNOWLEDGE_BASE_ROW_GRID_CLASS_NAME,
    KNOWLEDGE_BASE_SORT_KEY_LABELS,
    getKnowledgeBaseSortDirectionLabel,
} from './knowledgeBaseRowGrid';

const SKELETON_ROW_COUNT = 8;

interface KnowledgeBaseListColumnHeaderProps {
    onColumnSortClick?: (key: ServerSortKeyType) => void;
    sort?: ListSortI<ServerSortKeyType>;
}

export const KnowledgeBaseListColumnHeader = ({onColumnSortClick, sort}: KnowledgeBaseListColumnHeaderProps) => {
    const renderSortableColumn = (key: ServerSortKeyType) => {
        const label = KNOWLEDGE_BASE_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<ServerSortKeyType>
                defaultDirection={DEFAULT_SERVER_SORT_DIRECTIONS[key]}
                directionLabel={getKnowledgeBaseSortDirectionLabel}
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
                KNOWLEDGE_BASE_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.chunking, 'flex items-center')}>
                {renderSortableColumn('tools')}
            </span>

            <span className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.tags, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Tags
            </span>

            <span className={KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const KnowledgeBaseListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading knowledge bases"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <KnowledgeBaseListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(KNOWLEDGE_BASE_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <Skeleton className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-40')} />

                        <Skeleton
                            className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.chunking, 'my-0.5 h-4 w-24')}
                        />

                        <Skeleton
                            className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-14 rounded-full')}
                        />

                        <Skeleton className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.date, 'my-0.5 h-4 w-20')} />

                        <span className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default KnowledgeBaseListSkeleton;

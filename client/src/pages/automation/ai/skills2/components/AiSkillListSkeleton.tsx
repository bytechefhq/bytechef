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
    AI_SKILL_ROW_AREA_CLASS_NAMES,
    AI_SKILL_ROW_GRID_CLASS_NAME,
    AI_SKILL_SORT_KEY_LABELS,
    type AiSkillSortKeyType,
    DEFAULT_AI_SKILL_SORT_DIRECTIONS,
    getAiSkillSortDirectionLabel,
} from './aiSkillRowGrid';

interface AiSkillListColumnHeaderProps {
    onColumnSortClick?: (key: AiSkillSortKeyType) => void;
    sort?: ListSortI<AiSkillSortKeyType>;
}

export const AiSkillListColumnHeader = ({onColumnSortClick, sort}: AiSkillListColumnHeaderProps) => {
    const renderSortableColumn = (key: AiSkillSortKeyType) => {
        const label = AI_SKILL_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<AiSkillSortKeyType>
                defaultDirection={DEFAULT_AI_SKILL_SORT_DIRECTIONS[key]}
                directionLabel={getAiSkillSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(AI_SKILL_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={twMerge(AI_SKILL_ROW_AREA_CLASS_NAMES.name, 'justify-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(AI_SKILL_ROW_AREA_CLASS_NAMES.tags, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Tags
            </span>

            <span className={AI_SKILL_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={AI_SKILL_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const AiSkillListSkeleton = () => (
    <ListTableSkeleton
        columnHeader={<AiSkillListColumnHeader />}
        label="Loading skills"
        renderSkeletonRow={() => (
            <>
                <div className={twMerge(AI_SKILL_ROW_AREA_CLASS_NAMES.name, 'gap-1')}>
                    <ListSkeletonText className="w-40" />

                    <ListSkeletonText className="h-3 w-72" />
                </div>

                <Skeleton className={twMerge(AI_SKILL_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-16 rounded-full')} />

                <ListSkeletonText className={twMerge(AI_SKILL_ROW_AREA_CLASS_NAMES.date, 'w-20')} />

                <span className={twMerge(AI_SKILL_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
            </>
        )}
        rowGridClassName={AI_SKILL_ROW_GRID_CLASS_NAME}
    />
);

export default AiSkillListSkeleton;

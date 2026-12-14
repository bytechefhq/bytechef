import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME, ListSkeletonText} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    COMPONENT_RULE_ROW_AREA_CLASS_NAMES,
    COMPONENT_RULE_ROW_GRID_CLASS_NAME,
    COMPONENT_RULE_SORT_KEY_LABELS,
    type ComponentRuleSortKeyType,
    DEFAULT_COMPONENT_RULE_SORT_DIRECTIONS,
    getComponentRuleSortDirectionLabel,
} from './componentRuleRowGrid';

interface ComponentRuleListColumnHeaderProps {
    onColumnSortClick?: (key: ComponentRuleSortKeyType) => void;
    sort?: ListSortI<ComponentRuleSortKeyType>;
}

const ComponentRuleListColumnHeader = ({onColumnSortClick, sort}: ComponentRuleListColumnHeaderProps) => {
    const renderSortableColumn = (key: ComponentRuleSortKeyType) => {
        const label = COMPONENT_RULE_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<ComponentRuleSortKeyType>
                defaultDirection={DEFAULT_COMPONENT_RULE_SORT_DIRECTIONS[key]}
                directionLabel={getComponentRuleSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(COMPONENT_RULE_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={COMPONENT_RULE_ROW_AREA_CLASS_NAMES.action}>{renderSortableColumn('action')}</span>

            <span className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.phase, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Phase
            </span>

            <span className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.scope, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Applies to
            </span>

            <span className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.enabled, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Enabled
            </span>

            <span className={COMPONENT_RULE_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

export const ComponentRuleSkeletonRow = () => (
    <>
        <div className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.name, 'flex items-center gap-3')}>
            <Skeleton className="size-6 flex-none rounded" />

            <div className="flex flex-col gap-1">
                <ListSkeletonText className="w-40" />

                <ListSkeletonText className="h-3 w-56" />
            </div>
        </div>

        <Skeleton className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.action, 'h-5 w-24 rounded-full')} />

        <ListSkeletonText className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.phase, 'w-12')} />

        <ListSkeletonText className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.scope, 'w-24')} />

        <Skeleton className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.enabled, 'h-5 w-9 rounded-full')} />

        <span className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
    </>
);

export default ComponentRuleListColumnHeader;

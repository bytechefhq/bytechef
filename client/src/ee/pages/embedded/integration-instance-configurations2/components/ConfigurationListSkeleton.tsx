import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    CONFIGURATION_SORT_KEY_LABELS,
    type ConfigurationSortKeyType,
    DEFAULT_CONFIGURATION_SORT_DIRECTIONS,
    getConfigurationSortDirectionLabel,
} from '../utils/configurationStatus';
import {CONFIGURATION_ROW_AREA_CLASS_NAMES, CONFIGURATION_ROW_GRID_CLASS_NAME} from './configurationRowGrid';

const SKELETON_ROW_COUNT = 6;

interface ConfigurationListColumnHeaderProps {
    onColumnSortClick?: (key: ConfigurationSortKeyType) => void;
    sort?: ListSortI<ConfigurationSortKeyType>;
}

export const ConfigurationListColumnHeader = ({onColumnSortClick, sort}: ConfigurationListColumnHeaderProps) => {
    const renderSortableColumn = (key: ConfigurationSortKeyType) => {
        const label = CONFIGURATION_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<ConfigurationSortKeyType>
                defaultDirection={DEFAULT_CONFIGURATION_SORT_DIRECTIONS[key]}
                directionLabel={getConfigurationSortDirectionLabel}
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
                CONFIGURATION_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={CONFIGURATION_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.workflows, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Workflows
            </span>

            <span className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.tags, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Tags
            </span>

            <span className={CONFIGURATION_ROW_AREA_CLASS_NAMES.version}>{renderSortableColumn('version')}</span>

            <span className={CONFIGURATION_ROW_AREA_CLASS_NAMES.lastRun}>{renderSortableColumn('lastRun')}</span>

            <span className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.switch, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                On
            </span>

            <span className={CONFIGURATION_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const ConfigurationListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading configurations"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <ConfigurationListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(CONFIGURATION_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <Skeleton className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                        <Skeleton className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-40')} />

                        <Skeleton
                            className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.workflows, 'my-0.5 h-4 w-20')}
                        />

                        <Skeleton
                            className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-14 rounded-full')}
                        />

                        <Skeleton className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.version, 'h-5 w-10')} />

                        <Skeleton className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.lastRun, 'my-0.5 h-4 w-20')} />

                        <Skeleton
                            className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.switch, 'h-5 w-9 rounded-full')}
                        />

                        <span className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default ConfigurationListSkeleton;

import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {AssetFile, AssetFileSource} from '@/shared/middleware/graphql';

export type AssetFileSortKeyType = 'modified' | 'name' | 'size';

export type AssetFileSourceFilterType = 'all' | 'generated' | 'uploaded';

export const ASSET_FILE_SORT_KEYS: AssetFileSortKeyType[] = ['name', 'size', 'modified'];

export const ASSET_FILE_SORT_KEY_LABELS: Record<AssetFileSortKeyType, string> = {
    modified: 'Modified',
    name: 'Name',
    size: 'Size',
};

export const DEFAULT_ASSET_FILE_SORT_DIRECTIONS: Record<AssetFileSortKeyType, SortDirectionType> = {
    modified: 'desc',
    name: 'asc',
    size: 'desc',
};

export const DEFAULT_ASSET_FILE_SORT: ListSortI<AssetFileSortKeyType> = {direction: 'asc', key: 'name'};

export const ASSET_FILE_SOURCE_FILTERS: AssetFileSourceFilterType[] = ['all', 'uploaded', 'generated'];

export const ASSET_FILE_SOURCE_FILTER_LABELS: Record<AssetFileSourceFilterType, string> = {
    all: 'All',
    generated: 'Generated',
    uploaded: 'Uploaded',
};

export const ASSET_FILE_SOURCE_BY_FILTER: Record<Exclude<AssetFileSourceFilterType, 'all'>, AssetFileSource> = {
    generated: AssetFileSource.AiGenerated,
    uploaded: AssetFileSource.UserUpload,
};

export const toAssetFileSourceFilter = (source: string | null): AssetFileSourceFilterType => {
    if (source === AssetFileSource.AiGenerated) {
        return 'generated';
    }

    if (source === AssetFileSource.UserUpload) {
        return 'uploaded';
    }

    return 'all';
};

export const getAssetFileSortDirectionLabel = (key: AssetFileSortKeyType, direction: SortDirectionType) => {
    if (key === 'modified') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    if (key === 'size') {
        return direction === 'desc' ? 'Largest first' : 'Smallest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const toAssetFileDate = (value: unknown): Date | undefined => {
    if (value == null || value === '') {
        return undefined;
    }

    const millis = Number(value);

    const date = Number.isNaN(millis) ? new Date(String(value)) : new Date(millis);

    return Number.isNaN(date.getTime()) ? undefined : date;
};

export const compareAssetFiles = (
    firstFile: AssetFile,
    secondFile: AssetFile,
    sort: ListSortI<AssetFileSortKeyType>
) => {
    const directionFactor = sort.direction === 'asc' ? 1 : -1;

    if (sort.key === 'modified') {
        return compareOptionalDates(
            toAssetFileDate(firstFile.lastModifiedDate),
            toAssetFileDate(secondFile.lastModifiedDate),
            sort.direction
        );
    }

    if (sort.key === 'size') {
        return directionFactor * (Number(firstFile.sizeBytes) - Number(secondFile.sizeBytes));
    }

    return directionFactor * nameCollator.compare(firstFile.name, secondFile.name);
};

export const matchesAssetFileSearch = (file: AssetFile, normalizedSearchText: string) =>
    file.name.toLowerCase().includes(normalizedSearchText) ||
    (file.description ?? '').toLowerCase().includes(normalizedSearchText);

export const ASSET_FILE_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"size_date_."_"tags_tags_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_6rem_12rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_size_tags_date_menu"]',
].join(' ');

export const ASSET_FILE_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] flex min-w-0 items-center gap-2',
    size: '[grid-area:size] min-w-0',
    tags: '[grid-area:tags] flex min-w-0',
};

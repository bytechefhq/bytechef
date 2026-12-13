import {AiAutoMemoryI, getAiAutoMemoryTypeLabel} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';

export type MemorySortKeyType = 'title' | 'type' | 'updated';

export const MEMORY_SORT_KEYS: MemorySortKeyType[] = ['title', 'type', 'updated'];

export const DEFAULT_MEMORY_SORT_DIRECTIONS: Record<MemorySortKeyType, SortDirectionType> = {
    title: 'asc',
    type: 'asc',
    updated: 'desc',
};

export const DEFAULT_MEMORY_SORT: ListSortI<MemorySortKeyType> = {direction: 'desc', key: 'updated'};

export const MEMORY_SORT_KEY_LABELS: Record<MemorySortKeyType, string> = {
    title: 'Title',
    type: 'Type',
    updated: 'Updated',
};

export const getMemorySortDirectionLabel = (key: MemorySortKeyType, direction: SortDirectionType) => {
    if (key === 'updated') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const parseMemoryDate = (value: string): Date | undefined => {
    if (!value) {
        return undefined;
    }

    const date = new Date(value);

    return Number.isNaN(date.getTime()) ? undefined : date;
};

export const matchesMemorySearch = (memory: AiAutoMemoryI, normalizedSearchText: string) =>
    memory.title.toLowerCase().includes(normalizedSearchText) ||
    (memory.description ?? '').toLowerCase().includes(normalizedSearchText);

export const compareMemories = (
    firstMemory: AiAutoMemoryI,
    secondMemory: AiAutoMemoryI,
    sort: ListSortI<MemorySortKeyType>
) => {
    const directionFactor = sort.direction === 'asc' ? 1 : -1;

    if (sort.key === 'updated') {
        return compareOptionalDates(
            parseMemoryDate(firstMemory.updatedAt),
            parseMemoryDate(secondMemory.updatedAt),
            sort.direction
        );
    }

    if (sort.key === 'type') {
        const typeComparison = nameCollator.compare(
            getAiAutoMemoryTypeLabel(firstMemory.memoryType),
            getAiAutoMemoryTypeLabel(secondMemory.memoryType)
        );

        if (typeComparison !== 0) {
            return directionFactor * typeComparison;
        }

        return nameCollator.compare(firstMemory.title, secondMemory.title);
    }

    return directionFactor * nameCollator.compare(firstMemory.title, secondMemory.title);
};

export const MEMORY_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    description: '[grid-area:description] min-w-0',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] min-w-0',
    source: '[grid-area:source] min-w-0',
    type: '[grid-area:type] flex min-w-0 items-center',
    user: '[grid-area:user] min-w-0',
};

export const MEMORY_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"type_date_."_"description_description_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_8rem_minmax(0,1.5fr)_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_type_description_date_menu"]',
].join(' ');

export const EMBEDDED_MEMORY_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"type_date_."_"user_user_."_"source_source_."]',
    '@4xl/list2:grid-cols-[minmax(0,1.2fr)_8rem_minmax(0,1fr)_minmax(0,1fr)_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_type_user_source_date_menu"]',
].join(' ');

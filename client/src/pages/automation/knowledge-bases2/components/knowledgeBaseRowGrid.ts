import {
    type ServerSortKeyType,
    getServerSortDirectionLabel,
    getServerSortKeyLabels,
} from '@/pages/automation/servers2/utils/serverStatus';
import {type SortDirectionType} from '@/shared/components/list2/listSort';

export const KNOWLEDGE_BASE_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"chunking_date_."_"tags_tags_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_10rem_12rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_chunking_tags_date_menu"]',
].join(' ');

export const KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES = {
    chunking: '[grid-area:chunking] min-w-0',
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
    tags: '[grid-area:tags] flex min-w-0',
};

export const KNOWLEDGE_BASE_SORT_KEY_LABELS = getServerSortKeyLabels('Chunking');

export const getKnowledgeBaseSortDirectionLabel = (key: ServerSortKeyType, direction: SortDirectionType) => {
    if (key === 'tools') {
        return direction === 'desc' ? 'Largest first' : 'Smallest first';
    }

    return getServerSortDirectionLabel(key, direction);
};

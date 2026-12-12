import {getServerSortDirectionLabel} from '@/pages/automation/servers2/utils/serverStatus';

export const DOCUMENT_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"expand_name_name_menu"_"._chunks_date_."_"._tags_tags_."]',
    '@4xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_7rem_12rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"expand_name_chunks_tags_date_menu"]',
].join(' ');

export const DOCUMENT_ROW_AREA_CLASS_NAMES = {
    chunks: '[grid-area:chunks] min-w-0',
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    expand: '[grid-area:expand]',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
    tags: '[grid-area:tags] flex min-w-0',
};

export const DOCUMENT_SORT_KEY_LABELS = {modified: 'Created', name: 'Name', tools: 'Chunks'};

export const getDocumentSortDirectionLabel = getServerSortDirectionLabel;

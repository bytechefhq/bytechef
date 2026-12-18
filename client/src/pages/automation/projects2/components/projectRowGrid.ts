export const PROJECT_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 pr-[0.8125rem] pl-3',
    '[grid-template-areas:"expand_name_name_menu"_"._status_date_."_"._counts_counts_."_"._tags_tags_."]',
    '@xl/list2:[grid-template-areas:"expand_name_status_menu"_"._counts_date_."_"._tags_tags_."]',
    '@4xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_9rem_10rem_12rem_7rem_2.25rem] @5xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_12rem_10rem_12rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"expand_name_counts_tags_status_date_menu"]',
].join(' ');

export const PROJECT_ROW_AREA_CLASS_NAMES = {
    counts: '[grid-area:counts] min-w-0',
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    expand: '[grid-area:expand]',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
    status: '[grid-area:status] flex items-center justify-self-start @xl/list2:justify-self-end @4xl/list2:justify-self-start',
    tags: '[grid-area:tags] flex min-w-0',
};

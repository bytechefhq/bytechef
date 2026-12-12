export const SERVER_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.75rem_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_switch_menu"_"tools_date_._."_"tags_tags_._."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_9rem_12rem_7rem_2.75rem_2.25rem] @4xl/list2:[grid-template-areas:"name_tools_tags_date_switch_menu"]',
].join(' ');

export const SERVER_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
    switch: '[grid-area:switch] flex items-center justify-self-center',
    tags: '[grid-area:tags] flex min-w-0',
    tools: '[grid-area:tools] min-w-0',
};

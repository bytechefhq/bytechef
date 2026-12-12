export const APP_EVENT_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"fields_date_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_9rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_fields_date_menu"]',
].join(' ');

export const APP_EVENT_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    fields: '[grid-area:fields] min-w-0',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
};

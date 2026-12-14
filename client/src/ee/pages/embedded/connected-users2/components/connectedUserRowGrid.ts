export const CONNECTED_USER_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"check_name_date_menu"_"._integrations_status_."]',
    '@4xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_10rem_10rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"check_name_integrations_status_date_menu"]',
].join(' ');

export const CONNECTED_USER_ROW_AREA_CLASS_NAMES = {
    check: '[grid-area:check] flex items-center',
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    integrations: '[grid-area:integrations] flex min-w-0 items-center gap-1.5',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] min-w-0',
    status: '[grid-area:status] flex items-center justify-self-end @4xl/list2:justify-self-start',
};

export const CONNECTED_USER_ROW_CELL_CLASS_NAMES: Record<string, string> = {
    ...CONNECTED_USER_ROW_AREA_CLASS_NAMES,
    name: `${CONNECTED_USER_ROW_AREA_CLASS_NAMES.name} flex flex-col`,
    status: `${CONNECTED_USER_ROW_AREA_CLASS_NAMES.status} gap-1.5 text-sm`,
};

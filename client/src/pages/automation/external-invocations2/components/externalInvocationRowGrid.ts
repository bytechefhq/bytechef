const BASE_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"type_name_status_menu"_"._server_date_."]',
].join(' ');

export const EXTERNAL_INVOCATION_ROW_GRID_CLASS_NAME = [
    BASE_GRID_CLASS_NAME,
    '@4xl/list2:grid-cols-[1.5rem_11rem_minmax(8rem,1.5fr)_minmax(0,1fr)_minmax(0,1.5fr)_4.5rem_9.5rem_2.25rem]',
    '@4xl/list2:[grid-template-areas:"type_status_name_server_target_duration_date_menu"]',
].join(' ');

export const EXTERNAL_INVOCATION_ROW_WITH_USER_GRID_CLASS_NAME = [
    BASE_GRID_CLASS_NAME,
    '@4xl/list2:grid-cols-[1.5rem_11rem_minmax(8rem,1.5fr)_minmax(0,1fr)_minmax(0,1fr)_minmax(0,1.5fr)_4.5rem_9.5rem_2.25rem]',
    '@4xl/list2:[grid-template-areas:"type_status_name_server_user_target_duration_date_menu"]',
].join(' ');

const WIDE_ONLY_CLASS_NAME = 'hidden @4xl/list2:block';

export const EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    duration: `[grid-area:duration] text-sm text-content-neutral-secondary tabular-nums ${WIDE_ONLY_CLASS_NAME}`,
    menu: '[grid-area:menu] flex items-center justify-end',
    name: '[grid-area:name] flex min-w-0 items-center',
    server: '[grid-area:server] min-w-0 truncate text-sm text-content-neutral-secondary',
    status: '[grid-area:status] flex items-center justify-self-end @4xl/list2:justify-self-start',
    target: `[grid-area:target] min-w-0 truncate text-sm text-content-neutral-secondary ${WIDE_ONLY_CLASS_NAME}`,
    type: '[grid-area:type] flex items-center',
    user: `[grid-area:user] min-w-0 truncate text-sm text-content-neutral-secondary ${WIDE_ONLY_CLASS_NAME}`,
};

export const getExternalInvocationRowGridClassName = (showConnectedUser: boolean) =>
    showConnectedUser ? EXTERNAL_INVOCATION_ROW_WITH_USER_GRID_CLASS_NAME : EXTERNAL_INVOCATION_ROW_GRID_CLASS_NAME;

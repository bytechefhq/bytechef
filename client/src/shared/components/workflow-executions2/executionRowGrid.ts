export const EXECUTION_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"expand_name_status_menu"_"._context_date_."]',
    '@4xl/list2:grid-cols-[1.5rem_7rem_minmax(8rem,2fr)_minmax(0,1fr)_minmax(0,1fr)_3rem_4.5rem_9.5rem_2.25rem]',
    '@4xl/list2:[grid-template-areas:"expand_status_name_context_detail_version_duration_date_menu"]',
].join(' ');

const WIDE_ONLY_CLASS_NAME = 'hidden @4xl/list2:block';

export const EXECUTION_ROW_AREA_CLASS_NAMES = {
    context: '[grid-area:context] min-w-0 truncate text-sm text-content-neutral-secondary',
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    detail: `[grid-area:detail] min-w-0 truncate text-sm text-content-neutral-secondary ${WIDE_ONLY_CLASS_NAME}`,
    duration: `[grid-area:duration] text-sm text-content-neutral-secondary tabular-nums ${WIDE_ONLY_CLASS_NAME}`,
    expand: '[grid-area:expand] flex items-center',
    menu: '[grid-area:menu] flex items-center justify-end',
    name: '[grid-area:name] flex min-w-0 items-center',
    status: '[grid-area:status] flex items-center justify-self-end @4xl/list2:justify-self-start',
    version: `[grid-area:version] text-sm text-content-neutral-secondary tabular-nums ${WIDE_ONLY_CLASS_NAME}`,
};

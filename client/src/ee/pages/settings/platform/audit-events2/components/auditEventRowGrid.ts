export const AUDIT_EVENT_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"eventType_result"_"principal_principal"_"platform_date"]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_minmax(0,16rem)_7rem_7rem_11rem]',
    '@4xl/list2:[grid-template-areas:"eventType_principal_platform_result_date"]',
].join(' ');

export const AUDIT_EVENT_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    eventType: '[grid-area:eventType] flex min-w-0 items-center',
    platform: '[grid-area:platform] min-w-0',
    principal: '[grid-area:principal] min-w-0',
    result: '[grid-area:result] flex items-center justify-self-end @4xl/list2:justify-self-start',
};

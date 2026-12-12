export const TRIGGER_SUBSCRIPTION_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_status_menu"_"user_event_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_12rem_11rem_9rem_2.25rem] @4xl/list2:[grid-template-areas:"name_user_event_status_menu"]',
].join(' ');

export const TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES = {
    event: '[grid-area:event] min-w-0 justify-self-end text-right @4xl/list2:justify-self-stretch @4xl/list2:text-left',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
    status: '[grid-area:status] flex',
    user: '[grid-area:user] min-w-0',
};

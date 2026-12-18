export const CONFIGURATION_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_auto_2.25rem] items-center gap-x-3 gap-y-1 pr-[1.1875rem] pl-3',
    '[grid-template-areas:"expand_name_name_switch_menu"_"._version_lastRun_lastRun_."_"._workflows_workflows_workflows_."_"._tags_tags_tags_."]',
    '@xl/list2:[grid-template-areas:"expand_name_version_switch_menu"_"._workflows_lastRun_lastRun_."_"._tags_tags_tags_."]',
    '@4xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_8rem_10rem_12rem_9rem_2.75rem_2.25rem] @4xl/list2:[grid-template-areas:"expand_name_workflows_tags_version_lastRun_switch_menu"]',
].join(' ');

export const CONFIGURATION_ROW_AREA_CLASS_NAMES = {
    expand: '[grid-area:expand]',
    lastRun: '[grid-area:lastRun] flex min-w-0 items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
    switch: '[grid-area:switch] flex items-center justify-self-end',
    tags: '[grid-area:tags] flex min-w-0',
    version: '[grid-area:version] flex min-w-0 items-center gap-1.5',
    workflows: '[grid-area:workflows] min-w-0',
};

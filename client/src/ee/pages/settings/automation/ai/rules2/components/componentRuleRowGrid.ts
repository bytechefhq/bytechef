import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import {type ListSortI, type SortDirectionType, nameCollator} from '@/shared/components/list2/listSort';
import {ComponentRuleActionType} from '@/shared/middleware/graphql';

export const COMPONENT_RULE_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[auto_auto_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_name_enabled_menu"_"action_phase_scope_scope_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_14rem_5rem_8rem_4.5rem_2.25rem] @4xl/list2:[grid-template-areas:"name_action_phase_scope_enabled_menu"]',
].join(' ');

export const COMPONENT_RULE_ROW_AREA_CLASS_NAMES = {
    action: '[grid-area:action] flex min-w-0 items-center gap-1',
    enabled: '[grid-area:enabled] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] min-w-0',
    phase: '[grid-area:phase] flex items-center',
    scope: '[grid-area:scope] flex min-w-0 items-center',
};

export type ComponentRuleSortKeyType = 'action' | 'name';

export type ComponentRuleStatusFilterType = 'all' | 'disabled' | 'enabled';

export const COMPONENT_RULE_SORT_KEYS: ComponentRuleSortKeyType[] = ['name', 'action'];

export const COMPONENT_RULE_SORT_KEY_LABELS: Record<ComponentRuleSortKeyType, string> = {
    action: 'Action',
    name: 'Name',
};

export const DEFAULT_COMPONENT_RULE_SORT_DIRECTIONS: Record<ComponentRuleSortKeyType, SortDirectionType> = {
    action: 'asc',
    name: 'asc',
};

export const DEFAULT_COMPONENT_RULE_SORT: ListSortI<ComponentRuleSortKeyType> = {direction: 'asc', key: 'name'};

export const COMPONENT_RULE_STATUS_FILTERS: ComponentRuleStatusFilterType[] = ['all', 'enabled', 'disabled'];

export const COMPONENT_RULE_STATUS_FILTER_LABELS: Record<ComponentRuleStatusFilterType, string> = {
    all: 'All',
    disabled: 'Disabled',
    enabled: 'Enabled',
};

export const COMPONENT_RULE_ACTION_LABELS: Record<ComponentRuleActionType, string> = {
    [ComponentRuleActionType.Block]: 'Block',
    [ComponentRuleActionType.RequireApproval]: 'Require approval',
    [ComponentRuleActionType.Tag]: 'Tag',
};

const COMPONENT_RULE_ACTION_ORDER: ComponentRuleActionType[] = [
    ComponentRuleActionType.Block,
    ComponentRuleActionType.RequireApproval,
    ComponentRuleActionType.Tag,
];

export const getComponentRuleSortDirectionLabel = (key: ComponentRuleSortKeyType, direction: SortDirectionType) => {
    if (key === 'action') {
        return direction === 'asc' ? 'Strictest first' : 'Strictest last';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const getComponentRuleName = ({componentName, componentTitle, toolName}: ComponentRuleItemType) =>
    `${componentTitle || componentName} ${toolName || 'All tools'}`;

export const matchesComponentRuleStatusFilter = (
    componentRule: ComponentRuleItemType,
    statusFilter: ComponentRuleStatusFilterType
) => statusFilter === 'all' || componentRule.enabled === (statusFilter === 'enabled');

export const matchesComponentRuleSearch = (componentRule: ComponentRuleItemType, normalizedSearchText: string) =>
    [
        getComponentRuleName(componentRule),
        componentRule.componentName,
        componentRule.condition,
        componentRule.description,
        COMPONENT_RULE_ACTION_LABELS[componentRule.ruleAction],
    ].some((value) => value?.toLowerCase().includes(normalizedSearchText));

export const compareComponentRules = (
    firstComponentRule: ComponentRuleItemType,
    secondComponentRule: ComponentRuleItemType,
    sort: ListSortI<ComponentRuleSortKeyType>
) => {
    const directionFactor = sort.direction === 'asc' ? 1 : -1;

    const nameOrder =
        nameCollator.compare(getComponentRuleName(firstComponentRule), getComponentRuleName(secondComponentRule)) ||
        Number(firstComponentRule.id) - Number(secondComponentRule.id);

    if (sort.key === 'name') {
        return directionFactor * nameOrder;
    }

    const actionOrder =
        COMPONENT_RULE_ACTION_ORDER.indexOf(firstComponentRule.ruleAction) -
        COMPONENT_RULE_ACTION_ORDER.indexOf(secondComponentRule.ruleAction);

    return directionFactor * actionOrder || nameOrder;
};

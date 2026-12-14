import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import RiskLevelBadge from '@/ee/pages/settings/automation/ai/rules/components/RiskLevelBadge';
import useComponentRuleMutations from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleMutations';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {ComponentRuleActionType, ComponentRulePhase} from '@/shared/middleware/graphql';
import {EllipsisVerticalIcon, PencilIcon, Trash2Icon} from 'lucide-react';
import {type ComponentProps, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    COMPONENT_RULE_ACTION_LABELS,
    COMPONENT_RULE_ROW_AREA_CLASS_NAMES,
    COMPONENT_RULE_ROW_GRID_CLASS_NAME,
    getComponentRuleName,
} from './componentRuleRowGrid';

const ACTION_BADGE_STYLE_TYPES: Record<ComponentRuleActionType, ComponentProps<typeof Badge>['styleType']> = {
    [ComponentRuleActionType.Block]: 'destructive-outline',
    [ComponentRuleActionType.RequireApproval]: 'warning-outline',
    [ComponentRuleActionType.Tag]: 'secondary-filled',
};

interface ComponentRuleRow2Props {
    componentRule: ComponentRuleItemType;
    onEdit: (componentRule: ComponentRuleItemType) => void;
    workspaceId: string | null;
}

const ComponentRuleRow2 = ({componentRule, onEdit, workspaceId}: ComponentRuleRow2Props) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);

    const {deleteComponentRule, deletePending, setComponentRuleEnabled} = useComponentRuleMutations({
        onDeleteSettled: () => setShowDeleteDialog(false),
        workspaceId,
    });

    const name = getComponentRuleName(componentRule);
    const readOnly = workspaceId !== null && componentRule.workspaceId == null;

    return (
        <li className={LIST_ROW_CLASS_NAME} {...listRowAttributes(`component-rule-${componentRule.id}`)}>
            <div
                className={twMerge(
                    COMPONENT_RULE_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    !readOnly && LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (!readOnly && isCollapsibleRowClick(event)) {
                        onEdit(componentRule);
                    }
                }}
                role="presentation"
            >
                <div className={twMerge(COMPONENT_RULE_ROW_AREA_CLASS_NAMES.name, 'flex items-center gap-3')}>
                    {componentRule.componentIcon ? (
                        <LazyLoadSVG className="size-6 flex-none" src={componentRule.componentIcon} />
                    ) : (
                        <span className="size-6 flex-none rounded bg-surface-neutral-secondary" />
                    )}

                    <div className="flex min-w-0 flex-col items-start">
                        <div className="flex max-w-full min-w-0 items-center gap-2">
                            <button
                                className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
                                disabled={readOnly}
                                onClick={() => onEdit(componentRule)}
                                title={componentRule.description || undefined}
                                type="button"
                            >
                                {componentRule.componentTitle || componentRule.componentName}

                                <span className="ml-2 font-normal text-content-neutral-secondary">
                                    {componentRule.toolName || 'All tools'}
                                </span>
                            </button>

                            {componentRule.toolRiskLevel && <RiskLevelBadge riskLevel={componentRule.toolRiskLevel} />}
                        </div>

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span className="max-w-full truncate font-mono text-xs text-content-neutral-secondary">
                                    {componentRule.condition}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent className="max-w-md font-mono break-all">
                                {componentRule.condition}
                            </TooltipContent>
                        </Tooltip>
                    </div>
                </div>

                <div className={COMPONENT_RULE_ROW_AREA_CLASS_NAMES.action}>
                    <Badge
                        label={COMPONENT_RULE_ACTION_LABELS[componentRule.ruleAction]}
                        styleType={ACTION_BADGE_STYLE_TYPES[componentRule.ruleAction]}
                        weight="semibold"
                    />

                    {componentRule.strict && (
                        <Badge label="Fail closed" styleType="secondary-outline" weight="semibold" />
                    )}
                </div>

                <span
                    className={twMerge(
                        COMPONENT_RULE_ROW_AREA_CLASS_NAMES.phase,
                        'text-sm text-content-neutral-secondary'
                    )}
                >
                    {componentRule.phase === ComponentRulePhase.Before ? 'Before' : 'After'}
                </span>

                <span
                    className={twMerge(
                        COMPONENT_RULE_ROW_AREA_CLASS_NAMES.scope,
                        'text-sm text-content-neutral-secondary'
                    )}
                >
                    {componentRule.workspaceId == null ? 'All workspaces' : 'This workspace'}
                </span>

                <div className={COMPONENT_RULE_ROW_AREA_CLASS_NAMES.enabled} data-interactive>
                    <Switch
                        aria-label={`Enable ${name} rule`}
                        checked={componentRule.enabled}
                        disabled={readOnly}
                        onCheckedChange={(enabled) => setComponentRuleEnabled(componentRule, enabled)}
                    />
                </div>

                <div className={COMPONENT_RULE_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    {!readOnly && (
                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label={`More actions for ${name} rule`}
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                <DropdownMenuItem
                                    icon={<PencilIcon />}
                                    label="Edit"
                                    onClick={() => onEdit(componentRule)}
                                />

                                <DropdownMenuSeparator />

                                <DropdownMenuItem
                                    icon={<Trash2Icon />}
                                    label="Delete"
                                    onClick={() => setShowDeleteDialog(true)}
                                    variant="destructive"
                                />
                            </DropdownMenuContent>
                        </DropdownMenu>
                    )}
                </div>
            </div>

            <AlertDialog
                description="This action cannot be undone. Tool calls this rule governs will no longer be checked by it."
                isPending={deletePending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={() => deleteComponentRule(componentRule)}
                open={showDeleteDialog}
                title="Delete this rule?"
            />
        </li>
    );
};

export default ComponentRuleRow2;

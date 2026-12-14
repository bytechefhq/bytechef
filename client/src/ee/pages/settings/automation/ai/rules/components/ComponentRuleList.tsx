import AlertDialog from '@/components/AlertDialog';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Badge} from '@/components/ui/badge';
import {Button} from '@/components/ui/button';
import RiskLevelBadge from '@/ee/pages/settings/automation/ai/rules/components/RiskLevelBadge';
import useComponentRuleMutations from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleMutations';
import {type ComponentRulesQuery} from '@/shared/middleware/graphql';
import {PencilIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

export type ComponentRuleItemType = ComponentRulesQuery['componentRules'][number];

interface ComponentRuleListProps {
    componentRules: ComponentRuleItemType[];
    onEdit: (componentRule: ComponentRuleItemType) => void;
    workspaceId: string | null;
}

const ComponentRuleList = ({componentRules, onEdit, workspaceId}: ComponentRuleListProps) => {
    const [componentRuleToDelete, setComponentRuleToDelete] = useState<ComponentRuleItemType | undefined>();

    const {deleteComponentRule, deletePending, setComponentRuleEnabled} = useComponentRuleMutations({
        onDeleteSettled: () => setComponentRuleToDelete(undefined),
        workspaceId,
    });

    const handleDeleteConfirm = () => {
        if (componentRuleToDelete) {
            deleteComponentRule(componentRuleToDelete);
        }
    };

    return (
        <>
            <ul className="divide-y rounded-md border">
                {componentRules.map((componentRule) => {
                    const componentLabel = componentRule.componentTitle ?? componentRule.componentName;
                    const toolLabel = componentRule.toolName ?? 'all tools';
                    const isTenantWide = componentRule.workspaceId == null;
                    const readOnly = workspaceId !== null && isTenantWide;

                    return (
                        <li className="flex items-center justify-between gap-3 px-4 py-3" key={componentRule.id}>
                            <div className="flex min-w-0 items-center gap-3">
                                {componentRule.componentIcon ? (
                                    <LazyLoadSVG className="size-6 flex-none" src={componentRule.componentIcon} />
                                ) : (
                                    <span className="size-6 flex-none rounded bg-muted" />
                                )}

                                <div className="flex min-w-0 flex-col">
                                    <span className="text-sm font-semibold">
                                        {componentLabel}

                                        <span className="ml-2 font-normal text-muted-foreground">
                                            {componentRule.toolName ?? 'All tools'}
                                        </span>
                                    </span>

                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <span className="truncate font-mono text-xs text-muted-foreground">
                                                {componentRule.condition}
                                            </span>
                                        </TooltipTrigger>

                                        <TooltipContent className="max-w-md font-mono break-all">
                                            {componentRule.condition}
                                        </TooltipContent>
                                    </Tooltip>
                                </div>
                            </div>

                            <div className="flex flex-none items-center gap-2">
                                {isTenantWide && <Badge variant="outline">All workspaces</Badge>}

                                {componentRule.toolRiskLevel && (
                                    <RiskLevelBadge riskLevel={componentRule.toolRiskLevel} />
                                )}

                                <Badge variant="secondary">
                                    {componentRule.phase === 'BEFORE' ? 'Before' : 'After'}
                                </Badge>

                                <Badge
                                    variant={
                                        componentRule.ruleAction === 'BLOCK'
                                            ? 'destructive'
                                            : componentRule.ruleAction === 'REQUIRE_APPROVAL'
                                              ? 'default'
                                              : 'outline'
                                    }
                                >
                                    {componentRule.ruleAction === 'BLOCK'
                                        ? 'Block'
                                        : componentRule.ruleAction === 'REQUIRE_APPROVAL'
                                          ? 'Require approval'
                                          : 'Tag'}
                                </Badge>

                                {componentRule.strict && <Badge variant="outline">Fail closed</Badge>}

                                <Switch
                                    aria-label={`${componentLabel} ${toolLabel}`}
                                    checked={componentRule.enabled}
                                    disabled={readOnly}
                                    onCheckedChange={(checked) => setComponentRuleEnabled(componentRule, checked)}
                                />

                                {!readOnly && (
                                    <>
                                        <Button
                                            aria-label={`Edit ${componentLabel} ${toolLabel} rule`}
                                            onClick={() => onEdit(componentRule)}
                                            size="icon"
                                            variant="ghost"
                                        >
                                            <PencilIcon className="size-4" />
                                        </Button>

                                        <Button
                                            aria-label={`Delete ${componentLabel} ${toolLabel} rule`}
                                            onClick={() => setComponentRuleToDelete(componentRule)}
                                            size="icon"
                                            variant="ghost"
                                        >
                                            <Trash2Icon className="size-4" />
                                        </Button>
                                    </>
                                )}
                            </div>
                        </li>
                    );
                })}
            </ul>

            <AlertDialog
                description="This action cannot be undone. Tool calls this rule governs will no longer be checked by it."
                isPending={deletePending}
                onCancel={() => setComponentRuleToDelete(undefined)}
                onConfirm={handleDeleteConfirm}
                open={componentRuleToDelete !== undefined}
                title="Delete this rule?"
            />
        </>
    );
};

export default ComponentRuleList;

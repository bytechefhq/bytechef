import useBuildingRuleMutations from '@/pages/automation/ai/building-rules/hooks/useBuildingRuleMutations';
import {MAX_BUILDING_RULES} from '@/pages/automation/ai/building-rules/utils/buildingRuleLimits';
import {BuildingRuleGroup, BuildingRuleScope} from '@/shared/middleware/graphql';
import {ReactNode, useId} from 'react';

import BuildingRuleForm from './BuildingRuleForm';
import BuildingRuleItem from './BuildingRuleItem';

interface BuildingRuleSectionProps {
    actions?: ReactNode;
    description: string;
    group?: BuildingRuleGroup;
    projectId?: string;
    scope: BuildingRuleScope;
    title: string;
    workspaceId?: string;
}

const BuildingRuleSection = ({
    actions,
    description,
    group,
    projectId,
    scope,
    title,
    workspaceId,
}: BuildingRuleSectionProps) => {
    const {createBuildingRuleMutation} = useBuildingRuleMutations();

    const titleId = useId();

    const buildingRules = group?.buildingRules ?? [];
    const editable = group?.editable ?? false;

    return (
        <section aria-labelledby={titleId} className="flex flex-col gap-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-col">
                    <h2 className="text-sm font-semibold" id={titleId}>
                        {title}
                    </h2>

                    <p className="text-sm text-muted-foreground">{description}</p>
                </div>

                {actions}
            </div>

            {buildingRules.length > 0 && (
                <ul className="divide-y rounded-md border">
                    {buildingRules.map((buildingRule) => (
                        <BuildingRuleItem buildingRule={buildingRule} editable={editable} key={buildingRule.id} />
                    ))}
                </ul>
            )}

            {group && !editable && buildingRules.length === 0 && (
                <p className="text-sm text-muted-foreground">No rules yet.</p>
            )}

            {editable && buildingRules.length < MAX_BUILDING_RULES && (
                <BuildingRuleForm
                    label={`New ${title.toLowerCase()} rule`}
                    onSubmit={(text) =>
                        createBuildingRuleMutation.mutateAsync({input: {projectId, scope, text, workspaceId}})
                    }
                    pending={createBuildingRuleMutation.isPending}
                    submitLabel="Add rule"
                />
            )}

            {editable && buildingRules.length >= MAX_BUILDING_RULES && (
                <p className="text-sm text-muted-foreground">
                    {`There can be at most ${MAX_BUILDING_RULES} rules here. Delete or combine some to add more.`}
                </p>
            )}
        </section>
    );
};

export default BuildingRuleSection;

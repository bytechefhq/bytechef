import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import useBuildingRuleMutations from '@/pages/automation/ai/building-rules/hooks/useBuildingRuleMutations';
import {
    BuildingRuleOwnerType,
    getBuildingRuleOwnerLabel,
    toBuildingRuleInput,
} from '@/pages/automation/ai/building-rules/utils/buildingRuleOwners';
import {BuildingRuleDetails} from '@/shared/middleware/graphql';
import {PencilIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

import BuildingRuleForm from './BuildingRuleForm';

interface BuildingRuleItemProps {
    buildingRule: BuildingRuleDetails;
    owners: BuildingRuleOwnerType[];
    ruleCounts: Record<string, number>;
    withWorkspace: boolean;
}

const BuildingRuleItem = ({buildingRule, owners, ruleCounts, withWorkspace}: BuildingRuleItemProps) => {
    const [deleting, setDeleting] = useState(false);
    const [editing, setEditing] = useState(false);

    const {deleteBuildingRuleMutation, updateBuildingRuleMutation} = useBuildingRuleMutations();

    const handleUpdate = async (owner: BuildingRuleOwnerType, text: string) => {
        await updateBuildingRuleMutation.mutateAsync({id: buildingRule.id, input: toBuildingRuleInput(owner, text)});

        setEditing(false);
    };

    if (editing) {
        return (
            <li className="p-3">
                <BuildingRuleForm
                    initialOwner={buildingRule}
                    initialText={buildingRule.text}
                    label="Rule"
                    onCancel={() => setEditing(false)}
                    onSubmit={handleUpdate}
                    owners={owners}
                    pending={updateBuildingRuleMutation.isPending}
                    ruleCounts={ruleCounts}
                    submitLabel="Save"
                    withWorkspace={withWorkspace}
                />
            </li>
        );
    }

    return (
        <li className="flex items-center gap-3 px-3 py-2">
            <span className="min-w-0 flex-1 text-sm break-words">{buildingRule.text}</span>

            <Badge
                label={getBuildingRuleOwnerLabel(buildingRule, withWorkspace)}
                styleType="secondary-filled"
                weight="regular"
            />

            {buildingRule.editable ? (
                <div className="flex w-18 shrink-0 justify-end gap-1">
                    <Button
                        aria-label={`Edit rule: ${buildingRule.text}`}
                        icon={<PencilIcon />}
                        onClick={() => setEditing(true)}
                        size="iconSm"
                        variant="ghost"
                    />

                    <Button
                        aria-label={`Delete rule: ${buildingRule.text}`}
                        icon={<Trash2Icon />}
                        onClick={() => setDeleting(true)}
                        size="iconSm"
                        variant="ghost"
                    />
                </div>
            ) : (
                <span className="w-18 shrink-0 text-right text-xs text-muted-foreground">Read only</span>
            )}

            <AlertDialog
                description="The assistants stop following this rule. This action cannot be undone."
                isPending={deleteBuildingRuleMutation.isPending}
                onCancel={() => setDeleting(false)}
                onConfirm={() =>
                    deleteBuildingRuleMutation.mutate({id: buildingRule.id}, {onSettled: () => setDeleting(false)})
                }
                open={deleting}
                title="Delete this rule?"
            />
        </li>
    );
};

export default BuildingRuleItem;

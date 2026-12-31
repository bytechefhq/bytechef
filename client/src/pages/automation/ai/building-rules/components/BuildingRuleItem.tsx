import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import useBuildingRuleMutations from '@/pages/automation/ai/building-rules/hooks/useBuildingRuleMutations';
import {BuildingRule} from '@/shared/middleware/graphql';
import {PencilIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

import BuildingRuleForm from './BuildingRuleForm';

interface BuildingRuleItemProps {
    buildingRule: BuildingRule;
    editable: boolean;
}

const BuildingRuleItem = ({buildingRule, editable}: BuildingRuleItemProps) => {
    const [deleting, setDeleting] = useState(false);
    const [editing, setEditing] = useState(false);

    const {deleteBuildingRuleMutation, updateBuildingRuleMutation} = useBuildingRuleMutations();

    const handleUpdate = async (text: string) => {
        await updateBuildingRuleMutation.mutateAsync({id: buildingRule.id, text});

        setEditing(false);
    };

    if (editing) {
        return (
            <li className="p-3">
                <BuildingRuleForm
                    initialText={buildingRule.text}
                    label="Rule"
                    onCancel={() => setEditing(false)}
                    onSubmit={handleUpdate}
                    pending={updateBuildingRuleMutation.isPending}
                    submitLabel="Save"
                />
            </li>
        );
    }

    return (
        <li className="flex items-center justify-between gap-3 px-3 py-2">
            <span className="min-w-0 text-sm break-words">{buildingRule.text}</span>

            {editable && (
                <div className="flex shrink-0 gap-1">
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

import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox/ComboBox';
import {Textarea} from '@/components/ui/textarea';
import {
    MAX_BUILDING_RULES,
    MAX_BUILDING_RULE_LENGTH,
} from '@/pages/automation/ai/building-rules/utils/buildingRuleLimits';
import {
    BuildingRuleOwnerType,
    getBuildingRuleOwnerKey,
    getBuildingRuleOwnerLabel,
} from '@/pages/automation/ai/building-rules/utils/buildingRuleOwners';
import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {FormEvent, useState} from 'react';

interface BuildingRuleFormProps {
    initialOwner?: BuildingRuleOwnerType;
    initialText?: string;
    label: string;
    onCancel?: () => void;
    onSubmit: (owner: BuildingRuleOwnerType, text: string) => Promise<unknown>;
    owners: BuildingRuleOwnerType[];
    pending: boolean;
    ruleCounts: Record<string, number>;
    submitLabel: string;
    withWorkspace: boolean;
}

const BuildingRuleForm = ({
    initialOwner,
    initialText = '',
    label,
    onCancel,
    onSubmit,
    owners,
    pending,
    ruleCounts,
    submitLabel,
    withWorkspace,
}: BuildingRuleFormProps) => {
    const initialOwnerKey = initialOwner && getBuildingRuleOwnerKey(initialOwner);

    const [selectedOwnerKey, setSelectedOwnerKey] = useState(initialOwnerKey);
    const [text, setText] = useState(initialText);

    const selectableOwners =
        initialOwner && !owners.some((owner) => getBuildingRuleOwnerKey(owner) === initialOwnerKey)
            ? [initialOwner, ...owners]
            : owners;

    const defaultOwner =
        selectableOwners.length === 1 || selectableOwners[0]?.scope !== BuildingRuleScope.Project
            ? selectableOwners[0]
            : undefined;

    const selectedOwner =
        selectableOwners.find((owner) => getBuildingRuleOwnerKey(owner) === selectedOwnerKey) ?? defaultOwner;

    const ownerKey = selectedOwner && getBuildingRuleOwnerKey(selectedOwner);
    const trimmedText = text.trim();

    const full =
        ownerKey !== undefined && ownerKey !== initialOwnerKey && (ruleCounts[ownerKey] ?? 0) >= MAX_BUILDING_RULES;

    const disabled = !trimmedText || !selectedOwner || full || pending;

    const handleSubmit = async (event: FormEvent) => {
        event.preventDefault();

        if (disabled) {
            return;
        }

        try {
            await onSubmit(selectedOwner, trimmedText);

            setText(initialText);
        } catch {
            return;
        }
    };

    return (
        <form className="flex w-full flex-col gap-2" onSubmit={handleSubmit}>
            <Textarea
                aria-label={label}
                maxLength={MAX_BUILDING_RULE_LENGTH}
                onChange={(event) => setText(event.target.value)}
                placeholder="For example: Add an error handler to every workflow that sends messages."
                rows={2}
                value={text}
            />

            {full && (
                <p className="text-sm text-destructive" role="alert">
                    {`There are already ${MAX_BUILDING_RULES} rules with this scope. Delete or combine some first.`}
                </p>
            )}

            <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-xs text-muted-foreground tabular-nums">
                    {text.length}/{MAX_BUILDING_RULE_LENGTH}
                </span>

                <div className="flex flex-wrap items-center gap-2">
                    {selectableOwners.length > 1 && (
                        <div className="w-64">
                            <ComboBox
                                aria-label="Scope"
                                emptyMessage="No scope found."
                                items={selectableOwners.map((owner) => ({
                                    label: getBuildingRuleOwnerLabel(owner, withWorkspace),
                                    value: getBuildingRuleOwnerKey(owner),
                                }))}
                                onChange={(item) => setSelectedOwnerKey(item?.value)}
                                placeholder="Choose a scope"
                                value={ownerKey}
                            />
                        </div>
                    )}

                    {selectableOwners.length === 1 && (
                        <span className="text-sm text-muted-foreground">
                            {getBuildingRuleOwnerLabel(selectableOwners[0], withWorkspace)}
                        </span>
                    )}

                    {onCancel && (
                        <Button disabled={pending} label="Cancel" onClick={onCancel} type="button" variant="outline" />
                    )}

                    <Button disabled={disabled} label={submitLabel} type="submit" />
                </div>
            </div>
        </form>
    );
};

export default BuildingRuleForm;

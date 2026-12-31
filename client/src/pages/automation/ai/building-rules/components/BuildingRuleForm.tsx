import Button from '@/components/Button/Button';
import {Textarea} from '@/components/ui/textarea';
import {MAX_BUILDING_RULE_LENGTH} from '@/pages/automation/ai/building-rules/utils/buildingRuleLimits';
import {FormEvent, useState} from 'react';

interface BuildingRuleFormProps {
    initialText?: string;
    label: string;
    onCancel?: () => void;
    onSubmit: (text: string) => Promise<unknown>;
    pending: boolean;
    submitLabel: string;
}

const BuildingRuleForm = ({
    initialText = '',
    label,
    onCancel,
    onSubmit,
    pending,
    submitLabel,
}: BuildingRuleFormProps) => {
    const [text, setText] = useState(initialText);

    const trimmedText = text.trim();

    const handleSubmit = async (event: FormEvent) => {
        event.preventDefault();

        if (!trimmedText || pending) {
            return;
        }

        try {
            await onSubmit(trimmedText);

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

            <div className="flex items-center justify-between gap-2">
                <span className="text-xs text-muted-foreground tabular-nums">
                    {text.length}/{MAX_BUILDING_RULE_LENGTH}
                </span>

                <div className="flex gap-2">
                    {onCancel && (
                        <Button
                            disabled={pending}
                            label="Cancel"
                            onClick={onCancel}
                            size="sm"
                            type="button"
                            variant="outline"
                        />
                    )}

                    <Button disabled={!trimmedText || pending} label={submitLabel} size="sm" type="submit" />
                </div>
            </div>
        </form>
    );
};

export default BuildingRuleForm;

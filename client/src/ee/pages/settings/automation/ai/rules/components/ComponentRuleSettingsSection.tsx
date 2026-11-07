import Switch from '@/components/Switch/Switch';
import {Button} from '@/components/ui/button';
import {Input} from '@/components/ui/input';
import {Label} from '@/components/ui/label';
import {type ReactNode, useEffect, useState} from 'react';

export const MAX_APPROVAL_EXPIRES_IN_HOURS = 2160;

export interface ComponentRuleSettingsValuesI {
    approvalExpiresInHours: number;
    observeMode: boolean;
}

interface ComponentRuleSettingsSectionProps {
    approvalExpiryLabel: string;
    children?: ReactNode;
    componentRuleSettings?: ComponentRuleSettingsValuesI;
    description: string;
    disabled?: boolean;
    id: string;
    observeModeLabel: string;
    onSave: (componentRuleSettings: ComponentRuleSettingsValuesI) => void;
    title: string;
}

const parseApprovalExpiresInHours = (value: string): number | undefined => {
    if (!/^\d+$/.test(value.trim())) {
        return undefined;
    }

    const approvalExpiresInHours = Number(value);

    if (approvalExpiresInHours < 1 || approvalExpiresInHours > MAX_APPROVAL_EXPIRES_IN_HOURS) {
        return undefined;
    }

    return approvalExpiresInHours;
};

const ComponentRuleSettingsSection = ({
    approvalExpiryLabel,
    children,
    componentRuleSettings,
    description,
    disabled = false,
    id,
    observeModeLabel,
    onSave,
    title,
}: ComponentRuleSettingsSectionProps) => {
    const [approvalExpiresInHoursValue, setApprovalExpiresInHoursValue] = useState<string>('');

    const parsedApprovalExpiresInHours = parseApprovalExpiresInHours(approvalExpiresInHoursValue);

    const approvalExpiryInvalid = approvalExpiresInHoursValue !== '' && parsedApprovalExpiresInHours === undefined;

    const approvalExpiryChanged =
        componentRuleSettings !== undefined &&
        parsedApprovalExpiresInHours !== undefined &&
        parsedApprovalExpiresInHours !== componentRuleSettings.approvalExpiresInHours;

    const approvalExpiryInputId = `${id}-approval-expires-in-hours`;

    const handleObserveModeChange = (observeMode: boolean) => {
        if (!componentRuleSettings) {
            return;
        }

        onSave({approvalExpiresInHours: componentRuleSettings.approvalExpiresInHours, observeMode});
    };

    const handleApprovalExpirySave = () => {
        if (!componentRuleSettings || parsedApprovalExpiresInHours === undefined) {
            return;
        }

        onSave({approvalExpiresInHours: parsedApprovalExpiresInHours, observeMode: componentRuleSettings.observeMode});
    };

    useEffect(() => {
        setApprovalExpiresInHoursValue(
            componentRuleSettings ? String(componentRuleSettings.approvalExpiresInHours) : ''
        );
    }, [componentRuleSettings]);

    return (
        <fieldset aria-label={title} className="flex flex-col gap-3 rounded-md border-0 p-0">
            <div className="flex flex-col gap-0.5">
                <h2 className="text-sm font-semibold">{title}</h2>

                <p className="text-xs text-muted-foreground">{description}</p>
            </div>

            <Switch
                checked={componentRuleSettings?.observeMode ?? false}
                description="Evaluate every rule and record matches on the Audit Events page, without blocking any tool call or requesting approval."
                disabled={!componentRuleSettings || disabled}
                label={observeModeLabel}
                onCheckedChange={handleObserveModeChange}
            />

            <div className="flex flex-col gap-1">
                <Label htmlFor={approvalExpiryInputId}>{approvalExpiryLabel}</Label>

                <div className="flex items-center gap-2">
                    <Input
                        aria-invalid={approvalExpiryInvalid}
                        className="w-32"
                        disabled={!componentRuleSettings || disabled}
                        id={approvalExpiryInputId}
                        inputMode="numeric"
                        max={MAX_APPROVAL_EXPIRES_IN_HOURS}
                        min={1}
                        onChange={(event) => setApprovalExpiresInHoursValue(event.target.value)}
                        type="number"
                        value={approvalExpiresInHoursValue}
                    />

                    <Button
                        disabled={!approvalExpiryChanged || disabled}
                        onClick={handleApprovalExpirySave}
                        size="sm"
                        variant="outline"
                    >
                        Save
                    </Button>
                </div>

                {approvalExpiryInvalid ? (
                    <p className="text-xs text-destructive">
                        Enter a whole number of hours between 1 and {MAX_APPROVAL_EXPIRES_IN_HOURS}.
                    </p>
                ) : (
                    <p className="text-xs text-muted-foreground">
                        How long a rule-raised approval waits for a decision before the run fails.
                    </p>
                )}
            </div>

            {children}
        </fieldset>
    );
};

export default ComponentRuleSettingsSection;

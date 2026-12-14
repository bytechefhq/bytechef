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
    id: string;
    observeModeLabel: string;
    onSave: (componentRuleSettings: ComponentRuleSettingsValuesI) => void;
    showHeading?: boolean;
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
    id,
    observeModeLabel,
    onSave,
    showHeading = false,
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
    const observeModeSwitchId = `${id}-observe-mode`;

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
        <fieldset aria-label={title} className="flex flex-col gap-5 rounded-md border-0 p-0">
            {showHeading && (
                <div className="flex flex-col gap-0.5">
                    <h2 className="text-sm font-semibold">{title}</h2>

                    <p className="text-xs text-content-neutral-secondary">{description}</p>
                </div>
            )}

            <div className="flex items-start justify-between gap-6">
                <div className="flex flex-col gap-1">
                    <Label htmlFor={observeModeSwitchId}>{observeModeLabel}</Label>

                    <p className="text-xs text-content-neutral-secondary">
                        Evaluate every rule and record matches on the Audit Events page, without blocking any tool call
                        or requesting approval.
                    </p>
                </div>

                <Switch
                    aria-label={observeModeLabel}
                    checked={componentRuleSettings?.observeMode ?? false}
                    className="flex-none"
                    disabled={!componentRuleSettings}
                    id={observeModeSwitchId}
                    onCheckedChange={handleObserveModeChange}
                />
            </div>

            <div className="flex items-start justify-between gap-6">
                <div className="flex flex-col gap-1">
                    <Label htmlFor={approvalExpiryInputId}>{approvalExpiryLabel}</Label>

                    {approvalExpiryInvalid ? (
                        <p className="text-xs text-content-destructive-primary">
                            Enter a whole number of hours between 1 and {MAX_APPROVAL_EXPIRES_IN_HOURS}.
                        </p>
                    ) : (
                        <p className="text-xs text-content-neutral-secondary">
                            How long a rule-raised approval waits for a decision before the run fails.
                        </p>
                    )}
                </div>

                <div className="flex flex-none items-center gap-2">
                    <Input
                        aria-invalid={approvalExpiryInvalid}
                        className="h-8 w-24"
                        disabled={!componentRuleSettings}
                        id={approvalExpiryInputId}
                        inputMode="numeric"
                        max={MAX_APPROVAL_EXPIRES_IN_HOURS}
                        min={1}
                        onChange={(event) => setApprovalExpiresInHoursValue(event.target.value)}
                        type="number"
                        value={approvalExpiresInHoursValue}
                    />

                    <Button
                        disabled={!approvalExpiryChanged}
                        onClick={handleApprovalExpirySave}
                        size="sm"
                        variant="outline"
                    >
                        Save
                    </Button>
                </div>
            </div>

            {children}
        </fieldset>
    );
};

export default ComponentRuleSettingsSection;

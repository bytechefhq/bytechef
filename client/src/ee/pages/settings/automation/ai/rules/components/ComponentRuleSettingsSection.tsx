import Switch from '@/components/Switch/Switch';
import {Button} from '@/components/ui/button';
import {Input} from '@/components/ui/input';
import {Label} from '@/components/ui/label';
import useComponentRuleSettingsForm, {
    MAX_APPROVAL_EXPIRES_IN_HOURS,
} from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleSettingsForm';

interface ComponentRuleSettingsSectionProps {
    form: ReturnType<typeof useComponentRuleSettingsForm>;
    showHeading?: boolean;
    workspaceId: string | null;
}

const ComponentRuleSettingsSection = ({form, showHeading = false, workspaceId}: ComponentRuleSettingsSectionProps) => {
    const {
        approvalExpiresInHoursValue,
        approvalExpiryInvalid,
        handleReset,
        inherited,
        loaded,
        observeMode,
        pending,
        setApprovalExpiresInHoursValue,
        setObserveMode,
    } = form;

    const organizationLevel = workspaceId === null;

    const approvalExpiryLabel = organizationLevel ? 'Default approval expiry (hours)' : 'Approval expiry (hours)';
    const observeModeLabel = organizationLevel ? 'Observe mode by default' : 'Observe mode';
    const title = organizationLevel ? 'Organization default' : 'Workspace settings';

    const approvalExpiryInputId = 'component-rule-settings-approval-expires-in-hours';
    const observeModeSwitchId = 'component-rule-settings-observe-mode';

    return (
        <fieldset aria-label={title} className="flex flex-col gap-5 rounded-md border-0 p-0">
            {showHeading && (
                <div className="flex flex-col gap-0.5">
                    <h2 className="text-sm font-semibold">{title}</h2>

                    <p className="text-xs text-content-neutral-secondary">
                        {organizationLevel
                            ? 'Applies to every workspace that has no settings of its own.'
                            : 'Applies to agents in this workspace.'}
                    </p>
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
                    checked={observeMode}
                    className="flex-none"
                    disabled={!loaded}
                    id={observeModeSwitchId}
                    onCheckedChange={setObserveMode}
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

                <Input
                    aria-invalid={approvalExpiryInvalid}
                    className="h-8 w-24 flex-none"
                    disabled={!loaded}
                    id={approvalExpiryInputId}
                    inputMode="numeric"
                    max={MAX_APPROVAL_EXPIRES_IN_HOURS}
                    min={1}
                    onChange={(event) => setApprovalExpiresInHoursValue(event.target.value)}
                    type="number"
                    value={approvalExpiresInHoursValue}
                />
            </div>

            {!organizationLevel && loaded && inherited && (
                <p className="text-xs text-muted-foreground">Inherited from the organization default.</p>
            )}

            {!organizationLevel && loaded && !inherited && (
                <div>
                    <Button disabled={pending} onClick={handleReset} size="sm" variant="outline">
                        Reset to organization default
                    </Button>
                </div>
            )}
        </fieldset>
    );
};

export default ComponentRuleSettingsSection;

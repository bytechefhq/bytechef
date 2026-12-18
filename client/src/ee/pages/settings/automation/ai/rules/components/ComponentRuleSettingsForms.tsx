import {Button} from '@/components/ui/button';
import ComponentRuleSettingsSection from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsSection';
import useComponentRuleSettingsForm from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleSettingsForm';

interface ComponentRuleSettingsFormsProps {
    workspaceId: string | null;
}

const ComponentRuleSettingsForms = ({workspaceId}: ComponentRuleSettingsFormsProps) => {
    const form = useComponentRuleSettingsForm({workspaceId});

    const {changed, handleCancel, handleSave, pending, saveDisabled} = form;

    return (
        <div className="flex flex-col gap-4">
            <ComponentRuleSettingsSection form={form} showHeading workspaceId={workspaceId} />

            <div className="flex justify-end gap-2">
                <Button disabled={!changed || pending} onClick={handleCancel} size="sm" variant="outline">
                    Cancel
                </Button>

                <Button disabled={saveDisabled} onClick={handleSave} size="sm">
                    Save
                </Button>
            </div>
        </div>
    );
};

export default ComponentRuleSettingsForms;

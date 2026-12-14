import {Button} from '@/components/ui/button';
import ComponentRuleSettingsSection, {
    type ComponentRuleSettingsValuesI,
} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsSection';
import {
    useComponentRuleSettingsQuery,
    useResetComponentRuleSettingsMutation,
    useUpdateComponentRuleSettingsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface ComponentRuleSettingsFormsProps {
    showHeading?: boolean;
    workspaceId: string | null;
}

const ComponentRuleSettingsForms = ({showHeading, workspaceId}: ComponentRuleSettingsFormsProps) => {
    const queryClient = useQueryClient();

    const {data: componentRuleSettingsData} = useComponentRuleSettingsQuery({workspaceId});

    const invalidateComponentRuleSettings = () => {
        void queryClient.invalidateQueries({queryKey: ['ComponentRuleSettings']});
    };

    const resetComponentRuleSettingsMutation = useResetComponentRuleSettingsMutation({
        onSuccess: invalidateComponentRuleSettings,
    });
    const updateComponentRuleSettingsMutation = useUpdateComponentRuleSettingsMutation({
        onSuccess: invalidateComponentRuleSettings,
    });

    const componentRuleSettings = componentRuleSettingsData?.componentRuleSettings;

    const handleSettingsSave = ({approvalExpiresInHours, observeMode}: ComponentRuleSettingsValuesI) =>
        updateComponentRuleSettingsMutation.mutate({approvalExpiresInHours, observeMode, workspaceId});

    if (workspaceId === null) {
        return (
            <ComponentRuleSettingsSection
                approvalExpiryLabel="Default approval expiry (hours)"
                componentRuleSettings={componentRuleSettings}
                description="Applies to every workspace that has no settings of its own."
                id="component-rule-organization-settings"
                observeModeLabel="Observe mode by default"
                onSave={handleSettingsSave}
                showHeading={showHeading}
                title="Organization default"
            />
        );
    }

    return (
        <ComponentRuleSettingsSection
            approvalExpiryLabel="Approval expiry (hours)"
            componentRuleSettings={componentRuleSettings}
            description="Applies to agents in this workspace."
            id="component-rule-workspace-settings"
            observeModeLabel="Observe mode"
            onSave={handleSettingsSave}
            showHeading={showHeading}
            title="Workspace settings"
        >
            {componentRuleSettings?.inherited ? (
                <p className="text-xs text-muted-foreground">Inherited from the organization default.</p>
            ) : (
                componentRuleSettings && (
                    <div>
                        <Button
                            disabled={resetComponentRuleSettingsMutation.isPending}
                            onClick={() => resetComponentRuleSettingsMutation.mutate({workspaceId})}
                            size="sm"
                            variant="outline"
                        >
                            Reset to organization default
                        </Button>
                    </div>
                )
            )}
        </ComponentRuleSettingsSection>
    );
};

export default ComponentRuleSettingsForms;

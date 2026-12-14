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
    workspaceId?: string;
}

const ComponentRuleSettingsForms = ({workspaceId}: ComponentRuleSettingsFormsProps) => {
    const queryClient = useQueryClient();

    const {data: componentRuleSettingsData} = useComponentRuleSettingsQuery(
        {workspaceId},
        {enabled: workspaceId !== undefined}
    );
    const {data: tenantComponentRuleSettingsData} = useComponentRuleSettingsQuery({workspaceId: null});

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
    const tenantComponentRuleSettings = tenantComponentRuleSettingsData?.componentRuleSettings;

    const handleResetToTenantDefault = () => {
        if (workspaceId === undefined) {
            return;
        }

        resetComponentRuleSettingsMutation.mutate({workspaceId});
    };

    const handleTenantSettingsSave = ({approvalExpiresInHours, observeMode}: ComponentRuleSettingsValuesI) => {
        updateComponentRuleSettingsMutation.mutate({approvalExpiresInHours, observeMode, workspaceId: null});
    };

    const handleWorkspaceSettingsSave = ({approvalExpiresInHours, observeMode}: ComponentRuleSettingsValuesI) => {
        if (workspaceId === undefined) {
            return;
        }

        updateComponentRuleSettingsMutation.mutate({approvalExpiresInHours, observeMode, workspaceId});
    };

    return (
        <div className="grid gap-6 md:grid-cols-2">
            <ComponentRuleSettingsSection
                approvalExpiryLabel="Approval expiry (hours)"
                componentRuleSettings={componentRuleSettings}
                description="Applies to agents in the selected workspace."
                disabled={workspaceId === undefined}
                id="component-rule-workspace-settings"
                observeModeLabel="Observe mode"
                onSave={handleWorkspaceSettingsSave}
                title="Workspace settings"
            >
                {componentRuleSettings?.inherited ? (
                    <p className="text-xs text-muted-foreground">Inherited from the tenant default.</p>
                ) : (
                    componentRuleSettings && (
                        <div>
                            <Button
                                disabled={resetComponentRuleSettingsMutation.isPending}
                                onClick={handleResetToTenantDefault}
                                size="sm"
                                variant="outline"
                            >
                                Reset to tenant default
                            </Button>
                        </div>
                    )
                )}
            </ComponentRuleSettingsSection>

            <ComponentRuleSettingsSection
                approvalExpiryLabel="Default approval expiry (hours)"
                componentRuleSettings={tenantComponentRuleSettings}
                description="Applies to every workspace that has no settings of its own."
                id="component-rule-tenant-settings"
                observeModeLabel="Observe mode by default"
                onSave={handleTenantSettingsSave}
                title="Tenant default"
            />
        </div>
    );
};

export default ComponentRuleSettingsForms;

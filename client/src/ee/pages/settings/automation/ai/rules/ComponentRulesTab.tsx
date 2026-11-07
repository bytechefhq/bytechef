import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import {Button} from '@/components/ui/button';
import ComponentRuleDialog from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog';
import ComponentRuleList, {
    type ComponentRuleItemType,
} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import ComponentRuleSettingsSection, {
    type ComponentRuleSettingsValuesI,
} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsSection';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    useComponentRuleSettingsQuery,
    useComponentRulesQuery,
    useResetComponentRuleSettingsMutation,
    useUpdateComponentRuleSettingsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {ShieldCheckIcon} from 'lucide-react';
import {useState} from 'react';

const ComponentRulesTab = () => {
    const [dialogOpen, setDialogOpen] = useState(false);
    const [editedComponentRule, setEditedComponentRule] = useState<ComponentRuleItemType | undefined>(undefined);

    const workspaceId = useWorkspaceStore((state) =>
        state.currentWorkspaceId != null ? String(state.currentWorkspaceId) : undefined
    );

    const queryClient = useQueryClient();

    const {data, error, isLoading} = useComponentRulesQuery(
        {componentName: undefined, workspaceId},
        {enabled: workspaceId !== undefined}
    );
    const {data: componentRuleSettingsData} = useComponentRuleSettingsQuery(
        {workspaceId},
        {enabled: workspaceId !== undefined}
    );
    const {data: tenantComponentRuleSettingsData} = useComponentRuleSettingsQuery({workspaceId: null});

    const resetComponentRuleSettingsMutation = useResetComponentRuleSettingsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['ComponentRuleSettings']});
        },
    });

    const updateComponentRuleSettingsMutation = useUpdateComponentRuleSettingsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['ComponentRuleSettings']});
        },
    });

    const componentRules = data?.componentRules ?? [];
    const componentRuleSettings = componentRuleSettingsData?.componentRuleSettings;
    const tenantComponentRuleSettings = tenantComponentRuleSettingsData?.componentRuleSettings;

    const handleEdit = (componentRule: ComponentRuleItemType) => {
        setEditedComponentRule(componentRule);
        setDialogOpen(true);
    };

    const handleAdd = () => {
        setEditedComponentRule(undefined);
        setDialogOpen(true);
    };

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
        <PageLoader errors={[error]} loading={isLoading}>
            <div className="mt-4 flex flex-col gap-4">
                <div className="grid gap-6 md:grid-cols-2">
                    <ComponentRuleSettingsSection
                        approvalExpiryLabel="Approval expiry (hours)"
                        componentRuleSettings={componentRuleSettings}
                        description="Applies to agents in the current workspace."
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

                {componentRuleSettings?.observeMode && (
                    <div className="rounded-md border border-stroke-warning-secondary bg-surface-warning-secondary p-3 text-sm text-content-neutral-primary">
                        Observe mode is on. Rules are evaluated and recorded on the Audit Events page, but nothing is
                        blocked and no approval is requested.
                    </div>
                )}

                {componentRules.length > 0 ? (
                    <>
                        <div className="flex justify-end">
                            <Button onClick={handleAdd}>Add Rule</Button>
                        </div>

                        <ComponentRuleList
                            componentRules={componentRules}
                            onEdit={handleEdit}
                            workspaceId={workspaceId}
                        />
                    </>
                ) : (
                    <div className="flex flex-1 items-center justify-center py-12">
                        <EmptyList
                            button={<Button onClick={handleAdd}>Add Rule</Button>}
                            icon={<ShieldCheckIcon className="size-12 text-content-neutral-tertiary" />}
                            message="Rules conditionally block or tag individual tool calls based on their input."
                            title="No Component Rules"
                        />
                    </div>
                )}
            </div>

            <ComponentRuleDialog componentRule={editedComponentRule} onOpenChange={setDialogOpen} open={dialogOpen} />
        </PageLoader>
    );
};

export default ComponentRulesTab;

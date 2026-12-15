import Button from '@/components/Button/Button';
import PageLoader from '@/components/PageLoader';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import AddToolApprovalRuleDialog, {
    type NewToolApprovalRuleInputI,
} from '@/ee/pages/automation/ai-hub/settings/components/AddToolApprovalRuleDialog';
import BuiltInToolApprovals from '@/ee/pages/automation/ai-hub/settings/components/BuiltInToolApprovals';
import ToolApprovalRules from '@/ee/pages/automation/ai-hub/settings/components/ToolApprovalRules';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {
    AiHubToolApprovalRuleMode,
    useAiHubToolApprovalDefaultToolNamesQuery,
    useAiHubToolApprovalRulesQuery,
    useCreateAiHubToolApprovalRuleMutation,
    useDeleteAiHubToolApprovalRuleMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon} from 'lucide-react';
import {useMemo, useState} from 'react';

type ToolApprovalsTabType = 'built-in' | 'rules';

const DESCRIPTION = 'Choose which AI Hub tools ask for approval before they run in this workspace.';

const ToolApprovals = () => {
    const [activeTab, setActiveTab] = useState<ToolApprovalsTabType>('built-in');
    const [dialogOpen, setDialogOpen] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const tenantAdmin = useIsTenantAdmin();

    const queryClient = useQueryClient();

    const workspaceId = String(currentWorkspaceId ?? '');

    const {
        data: rulesData,
        error: rulesError,
        isLoading: rulesLoading,
    } = useAiHubToolApprovalRulesQuery({workspaceId}, {enabled: currentWorkspaceId != null});

    const {
        data: defaultToolNamesData,
        error: defaultToolNamesError,
        isLoading: defaultToolNamesLoading,
    } = useAiHubToolApprovalDefaultToolNamesQuery();

    const invalidateRules = () => queryClient.invalidateQueries({queryKey: ['aiHubToolApprovalRules']});

    const createRuleMutation = useCreateAiHubToolApprovalRuleMutation({onSuccess: invalidateRules});
    const deleteRuleMutation = useDeleteAiHubToolApprovalRuleMutation({onSuccess: invalidateRules});

    const rules = useMemo(() => rulesData?.aiHubToolApprovalRules ?? [], [rulesData]);

    const builtInToolNames = useMemo(
        () =>
            [...(defaultToolNamesData?.aiHubToolApprovalDefaultToolNames ?? [])].sort((left, right) =>
                left.localeCompare(right)
            ),
        [defaultToolNamesData]
    );

    const exemptToolNames = rules
        .filter((rule) => rule.mode === AiHubToolApprovalRuleMode.Exempt)
        .map((rule) => rule.toolName);

    const otherRules = rules
        .filter((rule) => !builtInToolNames.includes(rule.toolName))
        .sort((left, right) => left.toolName.localeCompare(right.toolName));

    const changing = createRuleMutation.isPending || deleteRuleMutation.isPending;

    const handleAddRule = ({mode, toolName}: NewToolApprovalRuleInputI) =>
        createRuleMutation.mutate({mode, toolName, workspaceId}, {onSuccess: () => setDialogOpen(false)});

    const handleApprovalChange = (toolName: string, approvalRequired: boolean) => {
        if (!approvalRequired) {
            createRuleMutation.mutate({mode: AiHubToolApprovalRuleMode.Exempt, toolName, workspaceId});

            return;
        }

        const exemptRule = rules.find(
            (rule) => rule.mode === AiHubToolApprovalRuleMode.Exempt && rule.toolName === toolName
        );

        if (exemptRule) {
            deleteRuleMutation.mutate({ruleId: exemptRule.id, workspaceId});
        }
    };

    return (
        <section aria-labelledby="tool-approvals-heading" className="flex flex-col gap-4">
            <div className="flex flex-col gap-1">
                <h2 className="text-base font-semibold" id="tool-approvals-heading">
                    Tool Approvals
                </h2>

                <p className="text-sm text-content-neutral-secondary">
                    {tenantAdmin ? DESCRIPTION : `${DESCRIPTION} Only admins can change this.`}
                </p>
            </div>

            <PageLoader errors={[rulesError, defaultToolNamesError]} loading={rulesLoading || defaultToolNamesLoading}>
                <Tabs onValueChange={(value) => setActiveTab(value as ToolApprovalsTabType)} value={activeTab}>
                    <div className="flex min-h-9 items-center justify-between gap-4">
                        <TabsList>
                            <TabsTrigger value="built-in">Built-in</TabsTrigger>

                            <TabsTrigger value="rules">Rules</TabsTrigger>
                        </TabsList>

                        {tenantAdmin && activeTab === 'rules' && (
                            <Button icon={<PlusIcon />} label="Add rule" onClick={() => setDialogOpen(true)} />
                        )}
                    </div>

                    <TabsContent className="mt-4" value="built-in">
                        <BuiltInToolApprovals
                            disabled={!tenantAdmin || changing}
                            exemptToolNames={exemptToolNames}
                            onApprovalChange={handleApprovalChange}
                            toolNames={builtInToolNames}
                        />
                    </TabsContent>

                    <TabsContent className="mt-4" value="rules">
                        <ToolApprovalRules
                            canManage={tenantAdmin}
                            disabled={changing}
                            onDeleteRule={(rule) => deleteRuleMutation.mutate({ruleId: rule.id, workspaceId})}
                            rules={otherRules}
                        />
                    </TabsContent>
                </Tabs>
            </PageLoader>

            {dialogOpen && (
                <AddToolApprovalRuleDialog
                    builtInToolNames={builtInToolNames}
                    existingRuleToolNames={otherRules.map((rule) => rule.toolName)}
                    onOpenChange={setDialogOpen}
                    onSubmit={handleAddRule}
                    open
                />
            )}
        </section>
    );
};

export default ToolApprovals;

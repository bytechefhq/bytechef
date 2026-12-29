import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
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
import {PlusIcon, ShieldCheckIcon} from 'lucide-react';
import {useMemo, useState} from 'react';

type ToolApprovalsTabType = 'built-in' | 'rules';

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
        <>
            <PageLoader
                className="min-h-0 flex-1"
                errors={[rulesError, defaultToolNamesError]}
                loading={rulesLoading || defaultToolNamesLoading}
            >
                <Tabs
                    className="flex-1"
                    onValueChange={(value) => setActiveTab(value as ToolApprovalsTabType)}
                    value={activeTab}
                >
                    <div className="flex min-h-9 items-center justify-between gap-4">
                        <TabsList variant="line">
                            <TabsTrigger value="built-in">Built-in</TabsTrigger>

                            <TabsTrigger value="rules">Rules</TabsTrigger>
                        </TabsList>

                        {tenantAdmin && activeTab === 'rules' && otherRules.length > 0 && (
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

                    <TabsContent className="mt-4 flex flex-col" value="rules">
                        {otherRules.length > 0 ? (
                            <ToolApprovalRules
                                canManage={tenantAdmin}
                                disabled={changing}
                                onDeleteRule={(rule) => deleteRuleMutation.mutate({ruleId: rule.id, workspaceId})}
                                rules={otherRules}
                            />
                        ) : (
                            <EmptyState
                                actions={tenantAdmin && <Button label="Add rule" onClick={() => setDialogOpen(true)} />}
                                description="A rule changes the approval of a tool that is not built in, such as a component tool."
                                icon={<ShieldCheckIcon />}
                                title="No rules yet"
                            />
                        )}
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
        </>
    );
};

export default ToolApprovals;

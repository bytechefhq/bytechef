import PageLoader from '@/components/PageLoader';
import ComponentRulesTab from '@/ee/pages/settings/automation/ai/rules/ComponentRulesTab';
import ComponentRules2 from '@/ee/pages/settings/automation/ai/rules2/ComponentRules2';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const WorkspaceAgentRules = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    const workspaceId = currentWorkspaceId?.toString();

    return (
        <ComponentsTabToolbarProvider>
            <LayoutContainer
                header={
                    <Header
                        centerTitle
                        description="Choose which tool calls AI agents in this workspace may make. The organization's rules apply here too."
                        position="main"
                        right={<ComponentsTabToolbarSlot />}
                        title={
                            <span className="flex items-center gap-2">
                                Agent Rules
                                <ComponentsTabCountSlot />
                            </span>
                        }
                    />
                }
                leftSidebarOpen={false}
            >
                <PageLoader loading={workspaceId === undefined}>
                    {workspaceId !== undefined &&
                        (isFeatureFlagEnabled('ff-7980') ? (
                            <ComponentRules2 key={workspaceId} workspaceId={workspaceId} />
                        ) : (
                            <div className="flex w-full flex-1 flex-col px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                                <ComponentRulesTab key={workspaceId} workspaceId={workspaceId} />
                            </div>
                        ))}
                </PageLoader>
            </LayoutContainer>
        </ComponentsTabToolbarProvider>
    );
};

export default WorkspaceAgentRules;

import PageLoader from '@/components/PageLoader';
import ComponentRulesTab from '@/ee/pages/settings/automation/ai/rules/ComponentRulesTab';
import {type AgentRulesLevelType} from '@/ee/pages/settings/automation/ai/rules/utils/agentRulesLevel';
import ComponentRules2 from '@/ee/pages/settings/automation/ai/rules2/ComponentRules2';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const DESCRIPTIONS: Record<AgentRulesLevelType, string> = {
    organization: 'Choose which tool calls AI agents may make in every workspace.',
    workspace: "Choose which tool calls AI agents in this workspace may make. The organization's rules apply here too.",
};

interface AgentRulesProps {
    level: AgentRulesLevelType;
}

const AgentRules = ({level}: AgentRulesProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    const workspaceId = level === 'organization' ? null : currentWorkspaceId?.toString();

    return (
        <ComponentsTabToolbarProvider>
            <LayoutContainer
                header={
                    <Header
                        centerTitle
                        description={DESCRIPTIONS[level]}
                        position="main"
                        right={<ComponentsTabToolbarSlot />}
                        title={
                            <span className="flex items-center gap-2">
                                <span>Agent Rules</span>

                                <BetaBadge />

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

export default AgentRules;

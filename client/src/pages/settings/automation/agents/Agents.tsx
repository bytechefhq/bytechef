import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import AgentRulesPanel from '@/ee/pages/settings/automation/ai/rules/AgentRulesPanel';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import BuildingRules from '@/pages/automation/ai/building-rules/BuildingRules';
import Memories from '@/pages/automation/ai/memories/Memories';
import {type MemoryOwnerType} from '@/pages/automation/ai/memories/hooks/useOwnedAiAutoMemories';
import Memories2 from '@/pages/automation/ai/memories2/Memories2';
import BetaBadge from '@/shared/components/BetaBadge';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    MEMORIES_SETTINGS_PATH,
    WORKSPACE_AGENT_RULES_SETTINGS_PATH,
    WORKSPACE_BUILDING_RULES_SETTINGS_PATH,
} from '@/shared/navigation/settingsPaths';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useNavigate} from 'react-router-dom';

export type AgentsTabType = 'building-rules' | 'memories' | 'rules';

const DESCRIPTIONS: Record<AgentsTabType, string> = {
    'building-rules': 'Standing rules the assistants follow when they build workflows and agents in this workspace.',
    memories: 'Facts agents stored while working in this workspace.',
    rules: "Choose which tool calls AI agents in this workspace may make. The organization's rules apply here too.",
};

const TAB_PATHS: Record<AgentsTabType, string> = {
    'building-rules': WORKSPACE_BUILDING_RULES_SETTINGS_PATH,
    memories: MEMORIES_SETTINGS_PATH,
    rules: WORKSPACE_AGENT_RULES_SETTINGS_PATH,
};

const TABS: {label: string; value: AgentsTabType}[] = [
    {label: 'Memories', value: 'memories'},
    {label: 'Agent Rules', value: 'rules'},
    {label: 'Building Rules', value: 'building-rules'},
];

interface AgentsProps {
    tab: AgentsTabType;
}

const Agents = ({tab}: AgentsProps) => {
    const aiHubEnabled = useApplicationInfoStore((state) => state.ai.hub.enabled);
    const edition = useApplicationInfoStore((state) => state.application?.edition);
    const isFeatureFlagEnabled = useFeatureFlagsStore();
    const tenantAdmin = useIsTenantAdmin();

    const navigate = useNavigate();

    const MemoriesComponent = isFeatureFlagEnabled('ff-7980') ? Memories2 : Memories;

    const memoryOwner: MemoryOwnerType = edition === EditionType.EE && aiHubEnabled ? 'deployments' : 'all';
    const rulesVisible = edition === EditionType.EE && tenantAdmin;

    const visibleTabs = TABS.filter(({value}) => value !== 'rules' || rulesVisible);

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description={DESCRIPTIONS[tab]}
                    position="main"
                    title={
                        <span className="flex items-center gap-2">
                            Agents
                            <BetaBadge />
                        </span>
                    }
                />
            }
            leftSidebarOpen={false}
        >
            <Tabs
                className="size-full"
                onValueChange={(value) => navigate(TAB_PATHS[value as AgentsTabType])}
                value={tab}
            >
                <ComponentsTabToolbarProvider>
                    <div className="flex min-h-9 flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                        <TabsList>
                            {visibleTabs.map(({label, value}) => (
                                <TabsTrigger key={value} value={value}>
                                    {label}

                                    {value === tab && <ComponentsTabCountSlot />}
                                </TabsTrigger>
                            ))}
                        </TabsList>

                        <ComponentsTabToolbarSlot />
                    </div>

                    <TabsContent className="flex flex-col" value="memories">
                        <MemoriesComponent owner={memoryOwner} tabbed />
                    </TabsContent>

                    <TabsContent className="flex flex-col" value="building-rules">
                        <BuildingRules level="workspace" />
                    </TabsContent>

                    {rulesVisible && (
                        <TabsContent className="flex flex-col" value="rules">
                            <AgentRulesPanel level="workspace" />
                        </TabsContent>
                    )}
                </ComponentsTabToolbarProvider>
            </Tabs>
        </LayoutContainer>
    );
};

export default Agents;

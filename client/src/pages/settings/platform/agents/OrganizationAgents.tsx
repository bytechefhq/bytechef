import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import AgentRulesPanel from '@/ee/pages/settings/automation/ai/rules/AgentRulesPanel';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import OrganizationBuildingRules from '@/pages/automation/ai/building-rules/OrganizationBuildingRules';
import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {AGENT_RULES_SETTINGS_PATH, ORGANIZATION_BUILDING_RULES_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useNavigate} from 'react-router-dom';

export type OrganizationAgentsTabType = 'building-rules' | 'rules';

const DESCRIPTIONS: Record<OrganizationAgentsTabType, string> = {
    'building-rules': 'Standing rules the assistants follow when they build workflows and agents in every workspace.',
    rules: 'Choose which tool calls AI agents may make in every workspace.',
};

const TAB_PATHS: Record<OrganizationAgentsTabType, string> = {
    'building-rules': ORGANIZATION_BUILDING_RULES_SETTINGS_PATH,
    rules: AGENT_RULES_SETTINGS_PATH,
};

const TABS: {label: string; value: OrganizationAgentsTabType}[] = [
    {label: 'Agent Rules', value: 'rules'},
    {label: 'Building Rules', value: 'building-rules'},
];

interface OrganizationAgentsProps {
    tab: OrganizationAgentsTabType;
}

const OrganizationAgents = ({tab}: OrganizationAgentsProps) => {
    const edition = useApplicationInfoStore((state) => state.application?.edition);

    const navigate = useNavigate();

    const rulesVisible = edition === EditionType.EE;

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
                onValueChange={(value) => navigate(TAB_PATHS[value as OrganizationAgentsTabType])}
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

                    {rulesVisible && (
                        <TabsContent className="flex flex-col" value="rules">
                            <AgentRulesPanel level="organization" />
                        </TabsContent>
                    )}

                    <TabsContent className="flex flex-col" value="building-rules">
                        <OrganizationBuildingRules />
                    </TabsContent>
                </ComponentsTabToolbarProvider>
            </Tabs>
        </LayoutContainer>
    );
};

export default OrganizationAgents;

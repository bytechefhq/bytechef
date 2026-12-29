import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import AiHubMemories from '@/ee/pages/automation/ai-hub/settings/AiHubMemories';
import ToolApprovals from '@/ee/pages/automation/ai-hub/settings/ToolApprovals';
import Tools from '@/ee/pages/automation/ai-hub/settings/Tools';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import BetaBadge from '@/shared/components/BetaBadge';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    AI_HUB_MEMORIES_SETTINGS_PATH,
    AI_HUB_TOOLS_SETTINGS_PATH,
    AI_HUB_TOOL_APPROVALS_SETTINGS_PATH,
} from '@/shared/navigation/settingsPaths';
import {useNavigate} from 'react-router-dom';

export type AiHubSettingsTabType = 'memories' | 'tool-approvals' | 'tools';

const ADMIN_MEMORIES_DESCRIPTION =
    'What the AI Hub assistant remembers about each user in this workspace. You can delete the memories of other users, but not edit them.';

const DESCRIPTIONS: Record<AiHubSettingsTabType, string> = {
    memories:
        'What the AI Hub assistant remembers about you in this workspace. You and organization admins can see it.',
    'tool-approvals': 'Choose which AI Hub tools ask for approval before they run in this workspace.',
    tools: 'Choose which connected components the AI Hub assistant can use in your chats. Other users are not affected.',
};

const TAB_PATHS: Record<AiHubSettingsTabType, string> = {
    memories: AI_HUB_MEMORIES_SETTINGS_PATH,
    'tool-approvals': AI_HUB_TOOL_APPROVALS_SETTINGS_PATH,
    tools: AI_HUB_TOOLS_SETTINGS_PATH,
};

const TABS: {label: string; value: AiHubSettingsTabType}[] = [
    {label: 'Memories', value: 'memories'},
    {label: 'Tools', value: 'tools'},
    {label: 'Tool Approvals', value: 'tool-approvals'},
];

interface AiHubSettingsProps {
    tab: AiHubSettingsTabType;
}

const AiHubSettings = ({tab}: AiHubSettingsProps) => {
    const tenantAdmin = useIsTenantAdmin();

    const navigate = useNavigate();

    const getDescription = () => {
        if (tab === 'memories' && tenantAdmin) {
            return ADMIN_MEMORIES_DESCRIPTION;
        }

        if (tab === 'tool-approvals' && !tenantAdmin) {
            return `${DESCRIPTIONS[tab]} Only admins can change this.`;
        }

        return DESCRIPTIONS[tab];
    };

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description={getDescription()}
                    position="main"
                    title={
                        <span className="flex items-center gap-2">
                            AI Hub
                            <BetaBadge />
                        </span>
                    }
                />
            }
            leftSidebarOpen={false}
        >
            <Tabs
                className="size-full"
                onValueChange={(value) => navigate(TAB_PATHS[value as AiHubSettingsTabType])}
                value={tab}
            >
                <ComponentsTabToolbarProvider>
                    <div className="flex min-h-9 shrink-0 flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                        <TabsList>
                            {TABS.map(({label, value}) => (
                                <TabsTrigger key={value} value={value}>
                                    {label}

                                    {value === tab && <ComponentsTabCountSlot />}
                                </TabsTrigger>
                            ))}
                        </TabsList>

                        <ComponentsTabToolbarSlot />
                    </div>

                    <TabsContent className="flex flex-col" value="memories">
                        <AiHubMemories />
                    </TabsContent>

                    <TabsContent className="flex flex-col px-4 pb-6 3xl:mx-auto 3xl:w-4/5" value="tools">
                        <Tools />
                    </TabsContent>

                    <TabsContent className="flex flex-col px-4 pb-6 3xl:mx-auto 3xl:w-4/5" value="tool-approvals">
                        <ToolApprovals />
                    </TabsContent>
                </ComponentsTabToolbarProvider>
            </Tabs>
        </LayoutContainer>
    );
};

export default AiHubSettings;

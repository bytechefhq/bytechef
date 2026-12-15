import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import AgentRulesPanel from '@/ee/pages/settings/automation/ai/rules/AgentRulesPanel';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';

const AgentRules = () => (
    <LayoutContainer
        header={
            <Header
                centerTitle
                description="Choose which tool calls AI agents may make in every workspace."
                position="main"
                title="Agents"
            />
        }
        leftSidebarOpen={false}
    >
        <Tabs className="size-full" value="rules">
            <ComponentsTabToolbarProvider>
                <div className="flex min-h-9 flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                    <TabsList>
                        <TabsTrigger value="rules">
                            <span>Agent Rules</span>

                            <BetaBadge className="ml-2" />

                            <ComponentsTabCountSlot />
                        </TabsTrigger>
                    </TabsList>

                    <ComponentsTabToolbarSlot />
                </div>

                <TabsContent className="flex flex-col" value="rules">
                    <AgentRulesPanel level="organization" />
                </TabsContent>
            </ComponentsTabToolbarProvider>
        </Tabs>
    </LayoutContainer>
);

export default AgentRules;

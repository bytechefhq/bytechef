import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import BetaBadge from '@/shared/components/BetaBadge';
import {ReactNode} from 'react';

export type ProjectListItemTabType = 'agents' | 'apps' | 'dataSyncs' | 'deployments' | 'workflows';

interface ProjectListItemTabsProps {
    actions?: ReactNode;
    activeTab: ProjectListItemTabType;
    agentCount?: number;
    agentsContent?: ReactNode;
    appCount?: number;
    appsContent?: ReactNode;
    dataSyncCount?: number;
    dataSyncsContent?: ReactNode;
    deploymentsContent: ReactNode;
    onTabChange: (tab: ProjectListItemTabType) => void;
    workflowCount?: number;
    workflowsContent: ReactNode;
}

const ProjectListItemTabs = ({
    actions,
    activeTab,
    agentCount,
    agentsContent,
    appCount,
    appsContent,
    dataSyncCount,
    dataSyncsContent,
    deploymentsContent,
    onTabChange,
    workflowCount,
    workflowsContent,
}: ProjectListItemTabsProps) => (
    <Tabs onValueChange={(value) => onTabChange(value as ProjectListItemTabType)} value={activeTab}>
        <div className="flex flex-wrap items-center justify-between gap-2">
            <TabsList>
                <TabsTrigger value="workflows">
                    {workflowCount === undefined ? 'Workflows' : `Workflows (${workflowCount})`}
                </TabsTrigger>

                {agentCount !== undefined && (
                    <TabsTrigger value="agents">
                        {`Agents (${agentCount})`}

                        <BetaBadge className="px-1.5 py-0 text-[10px] leading-4" />
                    </TabsTrigger>
                )}

                {dataSyncCount !== undefined && (
                    <TabsTrigger value="dataSyncs">
                        {`Data Syncs (${dataSyncCount})`}

                        <BetaBadge className="px-1.5 py-0 text-[10px] leading-4" />
                    </TabsTrigger>
                )}

                {appCount !== undefined && <TabsTrigger value="apps">{`Apps (${appCount})`}</TabsTrigger>}

                <TabsTrigger value="deployments">Deployments</TabsTrigger>
            </TabsList>

            {actions}
        </div>

        <TabsContent className="pt-2" value="workflows">
            {workflowsContent}
        </TabsContent>

        {agentCount !== undefined && (
            <TabsContent className="pt-2" value="agents">
                {agentsContent}
            </TabsContent>
        )}

        {dataSyncCount !== undefined && (
            <TabsContent className="pt-2" value="dataSyncs">
                {dataSyncsContent}
            </TabsContent>
        )}

        {appCount !== undefined && (
            <TabsContent className="pt-2" value="apps">
                {appsContent}
            </TabsContent>
        )}

        <TabsContent className="pt-2" value="deployments">
            {deploymentsContent}
        </TabsContent>
    </Tabs>
);

export default ProjectListItemTabs;

import Button from '@/components/Button/Button';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import {McpServer} from '@/shared/middleware/graphql';
import {PlusIcon} from 'lucide-react';
import {ComponentType, ReactNode, useState} from 'react';

import {isMcpServerToolComponent} from './utils/mcpServerToolComponents';

export type McpServerToolsTabType = 'components' | 'servers' | 'workflows';

export type McpComponentDialogModeType = 'components' | 'servers';

export interface McpServerComponentDialogProps {
    mcpServerId: string;
    mode?: McpComponentDialogModeType;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

export interface McpServerWorkflowDialogProps {
    mcpServer: McpServer;
    onClose: () => void;
}

export interface McpServerToolsContentProps {
    activeToolsTab: McpServerToolsTabType;
    canAddWorkflows?: boolean;
    canEdit?: boolean;
    mcpServer: McpServer;
    mcpServerToolsTabEnabled?: boolean;
    onAddComponentClick: () => void;
    onAddMcpServerClick?: () => void;
    onAddWorkflowsClick: () => void;
}

export interface McpServerTabsProps {
    canAddWorkflows?: boolean;
    canEdit?: boolean;
    connectContent: ReactNode;
    mcpComponentDialog: ComponentType<McpServerComponentDialogProps>;
    mcpServer: McpServer;
    mcpServerToolsTabEnabled?: boolean;
    toolsContent: ComponentType<McpServerToolsContentProps>;
    workflowDialog: ComponentType<McpServerWorkflowDialogProps>;
    workflowToolCount?: number;
    workflowsAddButtonHidden?: boolean;
}

const McpServerTabs = ({
    canAddWorkflows,
    canEdit = true,
    connectContent,
    mcpComponentDialog: McpComponentDialog,
    mcpServer,
    mcpServerToolsTabEnabled = false,
    toolsContent: ToolsContent,
    workflowDialog: WorkflowDialog,
    workflowToolCount = 0,
    workflowsAddButtonHidden = false,
}: McpServerTabsProps) => {
    const [activeTab, setActiveTab] = useState<McpServerToolsTabType | 'connect'>('components');
    const [mcpComponentDialogMode, setMcpComponentDialogMode] = useState<McpComponentDialogModeType>('components');
    const [showMcpComponentDialog, setShowMcpComponentDialog] = useState(false);
    const [showWorkflowDialog, setShowWorkflowDialog] = useState(false);

    const toolsTabs: McpServerToolsTabType[] = mcpServerToolsTabEnabled
        ? ['components', 'workflows', 'servers']
        : ['components', 'workflows'];

    const currentTab = activeTab === 'servers' && !mcpServerToolsTabEnabled ? 'components' : activeTab;

    const {componentToolCount, serverToolCount} = (mcpServer.mcpComponents ?? []).reduce(
        (toolCounts, mcpComponent) => {
            const mcpToolCount = mcpComponent?.mcpTools?.length ?? 0;

            if (mcpServerToolsTabEnabled && isMcpServerToolComponent(mcpComponent)) {
                return {...toolCounts, serverToolCount: toolCounts.serverToolCount + mcpToolCount};
            }

            return {...toolCounts, componentToolCount: toolCounts.componentToolCount + mcpToolCount};
        },
        {componentToolCount: 0, serverToolCount: 0}
    );

    const openMcpComponentDialog = (mode: McpComponentDialogModeType) => {
        setMcpComponentDialogMode(mode);
        setShowMcpComponentDialog(true);
    };

    const workflowsAddable = canAddWorkflows ?? canEdit;

    const addButtonShown = currentTab === 'workflows' ? workflowsAddable : canEdit;

    const handleAddClick = () => {
        if (currentTab === 'components') {
            openMcpComponentDialog('components');
        } else if (currentTab === 'servers') {
            openMcpComponentDialog('servers');
        } else {
            setShowWorkflowDialog(true);
        }
    };

    const addButtonLabels: Record<McpServerToolsTabType, string> = {
        components: 'Add Component',
        servers: 'Add MCP Server',
        workflows: 'Add Workflows',
    };

    return (
        <>
            <Tabs
                className="flex-1"
                onValueChange={(value) => setActiveTab(value as McpServerToolsTabType | 'connect')}
                value={currentTab}
            >
                <div className="flex flex-wrap items-center justify-between gap-2">
                    <TabsList>
                        <TabsTrigger value="components">Component Tools ({componentToolCount})</TabsTrigger>

                        <TabsTrigger value="workflows">Workflow Tools ({workflowToolCount})</TabsTrigger>

                        {mcpServerToolsTabEnabled && (
                            <TabsTrigger value="servers">MCP Server Tools ({serverToolCount})</TabsTrigger>
                        )}

                        <TabsTrigger value="connect">Connect</TabsTrigger>
                    </TabsList>

                    {addButtonShown &&
                        currentTab !== 'connect' &&
                        !(currentTab === 'workflows' && workflowsAddButtonHidden) && (
                            <Button
                                icon={<PlusIcon />}
                                label={addButtonLabels[currentTab]}
                                onClick={handleAddClick}
                                size="sm"
                                variant="secondary"
                            />
                        )}
                </div>

                {toolsTabs.map((toolsTab) => (
                    <TabsContent className="flex flex-col" key={toolsTab} value={toolsTab}>
                        <ToolsContent
                            activeToolsTab={toolsTab}
                            canAddWorkflows={workflowsAddable}
                            canEdit={canEdit}
                            mcpServer={mcpServer}
                            mcpServerToolsTabEnabled={mcpServerToolsTabEnabled}
                            onAddComponentClick={() => openMcpComponentDialog('components')}
                            onAddMcpServerClick={() => openMcpComponentDialog('servers')}
                            onAddWorkflowsClick={() => setShowWorkflowDialog(true)}
                        />
                    </TabsContent>
                ))}

                <TabsContent className="max-w-(--breakpoint-lg) pt-3" value="connect">
                    {connectContent}
                </TabsContent>
            </Tabs>

            {showMcpComponentDialog && (
                <McpComponentDialog
                    mcpServerId={mcpServer.id}
                    mode={mcpComponentDialogMode}
                    onOpenChange={setShowMcpComponentDialog}
                    open={showMcpComponentDialog}
                />
            )}

            {showWorkflowDialog && (
                <WorkflowDialog mcpServer={mcpServer} onClose={() => setShowWorkflowDialog(false)} />
            )}
        </>
    );
};

export default McpServerTabs;

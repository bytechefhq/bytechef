import Button from '@/components/Button/Button';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import {McpServer} from '@/shared/middleware/graphql';
import {PlusIcon} from 'lucide-react';
import {ComponentType, ReactNode, useState} from 'react';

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
    mcpServer: McpServer;
    mcpServerToolsTabEnabled?: boolean;
    onAddComponentClick: () => void;
    onAddMcpServerClick?: () => void;
    onAddWorkflowsClick: () => void;
}

export interface McpServerTabsProps {
    connectContent: ReactNode;
    mcpComponentDialog: ComponentType<McpServerComponentDialogProps>;
    mcpServer: McpServer;
    mcpServerToolsTabEnabled?: boolean;
    toolsContent: ComponentType<McpServerToolsContentProps>;
    workflowDialog: ComponentType<McpServerWorkflowDialogProps>;
}

const McpServerTabs = ({
    connectContent,
    mcpComponentDialog: McpComponentDialog,
    mcpServer,
    mcpServerToolsTabEnabled = false,
    toolsContent: ToolsContent,
    workflowDialog: WorkflowDialog,
}: McpServerTabsProps) => {
    const [activeTab, setActiveTab] = useState<McpServerToolsTabType | 'connect'>('components');
    const [mcpComponentDialogMode, setMcpComponentDialogMode] = useState<McpComponentDialogModeType>('components');
    const [showMcpComponentDialog, setShowMcpComponentDialog] = useState(false);
    const [showWorkflowDialog, setShowWorkflowDialog] = useState(false);

    const toolsTabs: McpServerToolsTabType[] = mcpServerToolsTabEnabled
        ? ['components', 'workflows', 'servers']
        : ['components', 'workflows'];

    const currentTab = activeTab === 'servers' && !mcpServerToolsTabEnabled ? 'components' : activeTab;

    const openMcpComponentDialog = (mode: McpComponentDialogModeType) => {
        setMcpComponentDialogMode(mode);
        setShowMcpComponentDialog(true);
    };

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
                onValueChange={(value) => setActiveTab(value as McpServerToolsTabType | 'connect')}
                value={currentTab}
            >
                <div className="flex flex-wrap items-center justify-between gap-2">
                    <TabsList>
                        <TabsTrigger value="components">Component Tools</TabsTrigger>

                        <TabsTrigger value="workflows">Workflow Tools</TabsTrigger>

                        {mcpServerToolsTabEnabled && <TabsTrigger value="servers">MCP Server Tools</TabsTrigger>}

                        <TabsTrigger value="connect">Connect</TabsTrigger>
                    </TabsList>

                    {currentTab !== 'connect' && (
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
                    <TabsContent className="pt-2" key={toolsTab} value={toolsTab}>
                        <ToolsContent
                            activeToolsTab={toolsTab}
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

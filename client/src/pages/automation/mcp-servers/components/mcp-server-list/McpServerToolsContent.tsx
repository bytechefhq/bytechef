import useMcpComponentList from '@/pages/automation/mcp-servers/components/mcp-component-list/hooks/useMcpComponentList';
import useMcpProjectList from '@/pages/automation/mcp-servers/components/mcp-project-workflow-list/hooks/useMcpProjectList';
import {McpServerToolsContentProps} from '@/shared/components/mcp-server/McpServerTabs';
import McpServerToolsPanel from '@/shared/components/mcp-server/McpServerToolsPanel';
import {isMcpServerToolComponent} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {McpActivePopoverProvider} from '@/shared/contexts/McpActivePopoverContext';

import McpComponentList from '../mcp-component-list/McpComponentList';
import McpProjectList from '../mcp-project-workflow-list/McpProjectList';

const McpServerToolsContent = ({
    mcpServer,
    mcpServerToolsTabEnabled = false,
    ...toolsContentProps
}: McpServerToolsContentProps) => {
    const {data: componentData, isMcpComponentsLoading} = useMcpComponentList(mcpServer.id!);
    const {isLoading: isProjectsLoading, mcpProjects} = useMcpProjectList(mcpServer.id!);

    const mcpComponents = componentData?.mcpComponentsByServerId ?? [];

    const componentToolCount = mcpComponents.filter(
        (mcpComponent) => !mcpServerToolsTabEnabled || !isMcpServerToolComponent(mcpComponent)
    ).length;

    const mcpServerToolCount = mcpComponents.filter((mcpComponent) => isMcpServerToolComponent(mcpComponent)).length;

    return (
        <McpActivePopoverProvider>
            <McpServerToolsPanel
                {...toolsContentProps}
                componentList={
                    <McpComponentList mcpServer={mcpServer} mcpServerToolsTabEnabled={mcpServerToolsTabEnabled} />
                }
                isComponentListEmpty={!isMcpComponentsLoading && !componentToolCount}
                isServerListEmpty={!isMcpComponentsLoading && !mcpServerToolCount}
                isWorkflowListEmpty={!isProjectsLoading && !mcpProjects?.length}
                serverList={<McpComponentList mcpServer={mcpServer} variant="servers" />}
                workflowList={<McpProjectList mcpServer={mcpServer} />}
            />
        </McpActivePopoverProvider>
    );
};

export default McpServerToolsContent;

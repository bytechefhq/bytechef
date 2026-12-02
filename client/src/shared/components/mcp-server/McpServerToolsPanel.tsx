import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import {ComponentIcon, ServerIcon, WorkflowIcon} from 'lucide-react';
import {ReactNode} from 'react';

import {McpServerToolsContentProps} from './McpServerTabs';

interface McpServerToolsPanelProps extends Omit<McpServerToolsContentProps, 'mcpServer' | 'mcpServerToolsTabEnabled'> {
    componentList: ReactNode;
    isComponentListEmpty: boolean;
    isServerListEmpty?: boolean;
    isWorkflowListEmpty: boolean;
    workflowEmptyStateAction?: ReactNode;
    serverList?: ReactNode;
    workflowList: ReactNode;
}

const McpServerToolsPanel = ({
    activeToolsTab,
    canAddWorkflows,
    canEdit = true,
    componentList,
    isComponentListEmpty,
    isServerListEmpty = true,
    isWorkflowListEmpty,
    onAddComponentClick,
    onAddMcpServerClick,
    onAddWorkflowsClick,
    serverList,
    workflowEmptyStateAction,
    workflowList,
}: McpServerToolsPanelProps) => {
    if (activeToolsTab === 'servers') {
        return isServerListEmpty ? (
            <div className="flex justify-center py-8">
                <EmptyList
                    button={<Button label="Add MCP Server" onClick={onAddMcpServerClick} />}
                    icon={<ServerIcon className="size-24 text-stroke-neutral-tertiary" />}
                    message="No MCP servers added to this server."
                    title="No MCP Servers"
                />
            </div>
        ) : (
            serverList
        );
    }

    if (activeToolsTab === 'components') {
        return isComponentListEmpty ? (
            <div className="flex justify-center py-8">
                <EmptyList
                    button={canEdit && <Button label="Add Component" onClick={onAddComponentClick} />}
                    icon={<ComponentIcon className="size-24 text-stroke-neutral-tertiary" />}
                    message="No components added to this server."
                    title="No Components"
                />
            </div>
        ) : (
            componentList
        );
    }

    return isWorkflowListEmpty ? (
        <div className="flex justify-center py-8">
            <EmptyList
                button={
                    (canAddWorkflows ?? canEdit) &&
                    (workflowEmptyStateAction ? (
                        <div className="flex items-center gap-2">
                            <Button label="Add Workflows" onClick={onAddWorkflowsClick} />

                            {workflowEmptyStateAction}
                        </div>
                    ) : (
                        <Button label="Add Workflows" onClick={onAddWorkflowsClick} />
                    ))
                }
                icon={<WorkflowIcon className="size-24 text-stroke-neutral-tertiary" />}
                message="No workflows added to this server."
                title="No Workflows"
            />
        </div>
    ) : (
        workflowList
    );
};

export default McpServerToolsPanel;

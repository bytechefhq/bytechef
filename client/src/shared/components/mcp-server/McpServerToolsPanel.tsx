import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import {ComponentIcon, ServerIcon, WorkflowIcon} from 'lucide-react';
import {ReactNode} from 'react';

import {McpServerToolsContentProps} from './McpServerTabs';

interface McpServerToolsPanelProps extends Omit<McpServerToolsContentProps, 'mcpServer' | 'mcpServerToolsTabEnabled'> {
    addWorkflowsLabel?: string;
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
    addWorkflowsLabel = 'Add Workflows',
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
            <div className="flex flex-1 items-center justify-center py-8">
                <EmptyList
                    button={canEdit && <Button label="Add MCP Server" onClick={onAddMcpServerClick} />}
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
            <div className="flex flex-1 items-center justify-center py-8">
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

    const workflowsAddable = canAddWorkflows ?? canEdit;

    const addWorkflowsButton = workflowsAddable && <Button label={addWorkflowsLabel} onClick={onAddWorkflowsClick} />;

    return isWorkflowListEmpty ? (
        <div className="flex flex-1 items-center justify-center py-8">
            <EmptyList
                button={
                    workflowsAddable && workflowEmptyStateAction ? (
                        <div className="flex items-center justify-center gap-2">
                            {addWorkflowsButton}

                            {workflowEmptyStateAction}
                        </div>
                    ) : (
                        addWorkflowsButton || workflowEmptyStateAction
                    )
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

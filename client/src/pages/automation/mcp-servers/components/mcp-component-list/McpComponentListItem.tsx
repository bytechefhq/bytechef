import McpComponentRolesBadge from '@/ee/pages/automation/mcp-servers/components/McpComponentRolesBadge';
import McpComponentRolesDialog from '@/ee/pages/automation/mcp-servers/components/McpComponentRolesDialog';
import McpComponentListItemDropdownMenu from '@/pages/automation/mcp-servers/components/mcp-component-list/McpComponentListItemDropdownMenu';
import useMcpComponentListItem from '@/pages/automation/mcp-servers/components/mcp-component-list/hooks/useMcpComponentListItem';
import {McpComponent, McpServer} from '@/shared/middleware/graphql';
import {useState} from 'react';

import McpComponentDialog from '../mcp-component-dialog/McpComponentDialog';
import McpComponentListItemLayout from './McpComponentListItemLayout';
import McpComponentToolList from './McpComponentToolList';

const McpComponentListItem = ({mcpComponent, mcpServer}: {mcpComponent: McpComponent; mcpServer: McpServer}) => {
    const [showRolesDialog, setShowRolesDialog] = useState(false);

    const {componentDefinition, setShowEditDialog, showEditDialog} = useMcpComponentListItem(
        mcpComponent.componentName,
        mcpComponent.componentVersion
    );

    return (
        <McpComponentListItemLayout
            badges={<McpComponentRolesBadge mcpComponentId={mcpComponent.id} mcpServer={mcpServer} />}
            dialog={
                <>
                    <McpComponentDialog
                        mcpComponent={mcpComponent}
                        mcpServerId={mcpServer.id}
                        onOpenChange={setShowEditDialog}
                        open={showEditDialog}
                    />

                    {showRolesDialog && (
                        <McpComponentRolesDialog
                            mcpComponent={mcpComponent}
                            mcpServer={mcpServer}
                            onOpenChange={setShowRolesDialog}
                        />
                    )}
                </>
            }
            dropdownMenu={
                <McpComponentListItemDropdownMenu
                    environmentId={+mcpServer.environmentId}
                    mcpComponent={mcpComponent}
                    onEditClick={() => setShowEditDialog(true)}
                    onRolesClick={() => setShowRolesDialog(true)}
                />
            }
            iconSrc={componentDefinition?.icon}
            mcpComponent={mcpComponent}
        >
            <McpComponentToolList
                componentName={mcpComponent.componentName}
                componentVersion={mcpComponent.componentVersion}
                connectionId={mcpComponent.connectionId}
                mcpServerId={mcpServer.id}
                mcpTools={mcpComponent.mcpTools}
                renderEditDialog={(open, onOpenChange) => (
                    <McpComponentDialog
                        mcpComponent={mcpComponent}
                        mcpServerId={mcpServer.id!}
                        onOpenChange={onOpenChange}
                        open={open}
                    />
                )}
            />
        </McpComponentListItemLayout>
    );
};

export default McpComponentListItem;

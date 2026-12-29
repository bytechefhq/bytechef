import {Dialog, DialogBody, DialogContent, DialogHeader, DialogMain} from '@/components/Dialog';
import LazyConnectionDialog from '@/pages/automation/connections2/components/LazyConnectionDialog';
import McpComponentDialogServerSelectionStep from '@/shared/components/mcp-server/McpComponentDialogServerSelectionStep';
import {type ComponentDefinitionBasic} from '@/shared/middleware/automation/configuration';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useState} from 'react';

interface AddMcpServerDialogProps {
    onClose: () => void;
}

interface SelectedMcpServerI {
    component: ComponentDefinitionBasic;
    slug: string | null;
}

const AddMcpServerDialog = ({onClose}: AddMcpServerDialogProps) => {
    const [selectedMcpServer, setSelectedMcpServer] = useState<SelectedMcpServerI>();

    const {data: componentDefinition, isError} = useGetComponentDefinitionQuery(
        {
            componentName: selectedMcpServer?.component.name ?? '',
            componentVersion: selectedMcpServer?.component.version ?? 1,
        },
        !!selectedMcpServer
    );

    if (selectedMcpServer && componentDefinition) {
        return (
            <LazyConnectionDialog
                componentDefinition={componentDefinition}
                componentDefinitions={[selectedMcpServer.component]}
                connectionTagsQueryKey={ConnectionKeys.connectionTags}
                connectionsQueryKey={ConnectionKeys.connections}
                initialPrefillValue={selectedMcpServer.slug ?? undefined}
                initialVisibility="PRIVATE"
                onClose={onClose}
                useCreateConnectionMutation={useCreateConnectionMutation}
                useGetConnectionTagsQuery={useGetConnectionTagsQuery}
            />
        );
    }

    return (
        <Dialog onOpenChange={(open) => !open && onClose()} open>
            <DialogContent size="lg">
                <DialogMain>
                    <DialogHeader
                        description="Choose a known MCP server, or connect to any other MCP server by its URL."
                        title="Add MCP server"
                    />

                    <DialogBody>
                        {isError && (
                            <p className="text-sm text-content-destructive-primary" role="alert">
                                The MCP server could not be opened. Try again.
                            </p>
                        )}

                        <McpComponentDialogServerSelectionStep
                            onMcpServerSelect={(component, slug) => setSelectedMcpServer({component, slug})}
                            open
                        />
                    </DialogBody>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AddMcpServerDialog;

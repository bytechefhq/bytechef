import Button from '@/components/Button/Button';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import EnvironmentBadge from '@/shared/components/EnvironmentBadge';
import ConnectionDialog from '@/shared/components/connection/ConnectionDialog';
import {ComponentConnection, WorkflowTestConfigurationConnection} from '@/shared/middleware/platform/configuration';
import {PlusIcon} from 'lucide-react';

import usePropertyScriptCodeEditorDialogRightPanelConnectionsSelect from './hooks/usePropertyScriptCodeEditorDialogRightPanelConnectionsSelect';

export interface PropertyScriptCodeEditorDialogRightPanelConnectionsSelectProps {
    componentConnection: ComponentConnection;
    workflowId: string;
    workflowNodeName: string;
    workflowTestConfigurationConnection?: WorkflowTestConfigurationConnection;
}

const PropertyScriptCodeEditorDialogRightPanelConnectionsSelect = ({
    componentConnection,
    workflowId,
    workflowNodeName,
    workflowTestConfigurationConnection,
}: PropertyScriptCodeEditorDialogRightPanelConnectionsSelectProps) => {
    const {
        ConnectionKeys,
        componentDefinition,
        componentDefinitions,
        connectionId,
        connections,
        handleValueChange,
        setShowNewConnectionDialog,
        showNewConnectionDialog,
        useCreateConnectionMutation,
        useGetConnectionTagsQuery,
    } = usePropertyScriptCodeEditorDialogRightPanelConnectionsSelect({
        componentConnection,
        workflowId,
        workflowNodeName,
        workflowTestConfigurationConnection,
    });

    const readOnly = useWorkflowEditorReadOnly();

    return (
        <>
            <Select
                disabled={readOnly}
                onValueChange={(value) => handleValueChange(+value, componentConnection.key)}
                required={componentConnection.required}
                value={connectionId ? connectionId.toString() : undefined}
            >
                <div className="flex space-x-2">
                    <SelectTrigger>
                        <SelectValue placeholder="Choose Connection..." />
                    </SelectTrigger>

                    {!readOnly && (
                        <Button
                            className="mt-auto"
                            icon={<PlusIcon />}
                            onClick={() => setShowNewConnectionDialog(true)}
                            size="icon"
                            title="Create a new connection"
                            variant="outline"
                        />
                    )}
                </div>

                <SelectContent>
                    {connections &&
                        connections.map((connection) => (
                            <SelectItem key={connection.id} value={connection.id!.toString()}>
                                <div className="flex items-center">
                                    <span className="mr-1">{connection.name}</span>

                                    <span className="text-xs text-content-neutral-secondary">
                                        {connection?.tags?.map((tag) => tag.name).join(', ')}
                                    </span>

                                    <EnvironmentBadge environmentId={connection.environmentId!} />
                                </div>
                            </SelectItem>
                        ))}
                </SelectContent>
            </Select>

            {showNewConnectionDialog && componentDefinitions && (
                <ConnectionDialog
                    componentDefinition={componentDefinition}
                    componentDefinitions={componentDefinitions}
                    connectionTagsQueryKey={ConnectionKeys!.connectionTags}
                    connectionsQueryKey={ConnectionKeys!.connections}
                    onClose={() => setShowNewConnectionDialog(false)}
                    useCreateConnectionMutation={useCreateConnectionMutation}
                    useGetConnectionTagsQuery={useGetConnectionTagsQuery!}
                />
            )}
        </>
    );
};

export default PropertyScriptCodeEditorDialogRightPanelConnectionsSelect;

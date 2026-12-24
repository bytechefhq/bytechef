import Button from '@/components/Button/Button';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import EnvironmentBadge from '@/shared/components/EnvironmentBadge';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetConnectionDefinitionQuery} from '@/shared/queries/platform/connectionDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {DataMessagePartProps, useAui} from '@assistant-ui/react';
import {CheckIcon} from 'lucide-react';
import {useEffect, useMemo, useState} from 'react';

export interface SelectConnectionDataI {
    componentLabel: string;
    componentName: string;
    kind: 'select-connection';
    pickedLabel?: string;
}

/**
 * Renders the LLM's selectConnection tool result as a dropdown of the workspace's existing connections for a
 * component. Companion to {@code CreateConnectionMessage} (the "create new" intent). On pick, the choice is
 * dispatched as a system message ("User picked: <name>") via the assistant-ui thread runtime so the agent's
 * next turn reads it from chat memory. The dropdown dims once a later message lands on the thread.
 */
const SelectConnectionMessage = ({data}: DataMessagePartProps<SelectConnectionDataI>) => {
    const [pickedConnection, setPickedConnection] = useState<{id: number; name: string} | undefined>();
    const [supersededByLaterMessage, setSupersededByLaterMessage] = useState(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const aui = useAui();

    const connectionDefinitionQuery = useGetConnectionDefinitionQuery(
        {componentName: data.componentName, componentVersion: 1},
        Boolean(data.componentName)
    );

    const connectionDefinition = connectionDefinitionQuery.data;

    const connectionsQuery = useGetWorkspaceConnectionsQuery(
        {
            componentName: data.componentName,
            connectionVersion: connectionDefinition?.version,
            environmentId: currentEnvironmentId,
            id: currentWorkspaceId!,
        },
        Boolean(connectionDefinition?.version) && currentWorkspaceId != null
    );

    const existingConnections = connectionsQuery.data;

    const selectableConnections = useMemo(
        () => (existingConnections ?? []).filter((connection) => connection.id != null && connection.id > 0),
        [existingConnections]
    );

    useEffect(() => {
        const initialMessageCount = aui.thread.getState().messages.length;

        return aui.subscribe(() => {
            const currentCount = aui.thread.getState().messages.length;

            if (currentCount > initialMessageCount) {
                setSupersededByLaterMessage(true);
            }
        });
    }, [aui]);

    const handleSelectChange = (value: string) => {
        const connectionId = Number(value);
        const connection = selectableConnections.find((candidate) => candidate.id === connectionId);

        if (!connection || connection.id == null) {
            return;
        }

        setPickedConnection({id: connection.id, name: connection.name});

        aui.thread.append({
            content: [{text: `User picked: ${connection.name} (ID: ${connection.id})`, type: 'text'}],
            role: 'system',
        });
    };

    const pickedName = pickedConnection?.name ?? data.pickedLabel;

    if (pickedName) {
        return (
            <div className="mt-2 flex items-center gap-2 text-sm">
                <CheckIcon className="size-4 text-content-success-primary" />

                <span>
                    Picked: <span className="font-medium">{pickedName}</span>
                </span>
            </div>
        );
    }

    if (connectionDefinitionQuery.isError || connectionsQuery.isError) {
        const handleRetry = () => {
            if (connectionDefinitionQuery.isError) {
                void connectionDefinitionQuery.refetch();
            }

            if (connectionsQuery.isError) {
                void connectionsQuery.refetch();
            }
        };

        return (
            <div className="mt-2 flex items-center gap-2">
                <span className="text-sm text-destructive">Could not load {data.componentLabel} connections.</span>

                <Button label="Retry" onClick={handleRetry} variant="outline" />
            </div>
        );
    }

    if (connectionDefinitionQuery.isLoading || connectionsQuery.isLoading) {
        return <div className="mt-2 text-sm text-muted-foreground">Loading {data.componentLabel} connections...</div>;
    }

    const isEmpty = selectableConnections.length === 0;

    if (isEmpty) {
        return (
            <div className="mt-2 rounded-md border border-border bg-muted/30 p-3 text-sm text-muted-foreground">
                No existing {data.componentLabel} connection in this workspace. Ask the assistant to create one.
            </div>
        );
    }

    return (
        <div className={`mt-2 flex w-full min-w-0 items-center gap-2 ${supersededByLaterMessage ? 'opacity-60' : ''}`}>
            <Select disabled={supersededByLaterMessage} onValueChange={handleSelectChange}>
                <div className="min-w-0 flex-1">
                    <SelectTrigger>
                        <SelectValue placeholder={`Choose ${data.componentLabel} connection...`} />
                    </SelectTrigger>
                </div>

                <SelectContent>
                    {selectableConnections.map((connection) => (
                        <SelectItem key={connection.id} value={connection.id!.toString()}>
                            <div className="flex items-center space-x-1">
                                <span>{connection.name}</span>

                                {connection.tags && connection.tags.length > 0 && (
                                    <span className="text-xs text-gray-500">
                                        {connection.tags.map((tag) => tag.name).join(', ')}
                                    </span>
                                )}

                                {connection.environmentId != null && (
                                    <EnvironmentBadge environmentId={+connection.environmentId} />
                                )}
                            </div>
                        </SelectItem>
                    ))}
                </SelectContent>
            </Select>
        </div>
    );
};

export default SelectConnectionMessage;

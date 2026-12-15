import Button from '@/components/Button/Button';
import ConnectionDialog from '@/shared/components/connection/ConnectionDialog';
import {Connection} from '@/shared/middleware/automation/configuration';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {DataMessagePartProps, useAui} from '@assistant-ui/react';
import {useQueryClient} from '@tanstack/react-query';
import {CheckIcon} from 'lucide-react';
import {useEffect, useRef, useState} from 'react';

export interface CreateConnectionDataI {
    componentLabel: string;
    componentName: string;
    kind: 'create-connection';
    suggestedName?: string;
}

/**
 * Renders the LLM's createConnection tool result as a single "Connect &lt;Component&gt;" button that opens
 * the ConnectionDialog. Companion to {@code SelectConnectionMessage} (the "pick an existing connection"
 * intent): splitting the two intents across separate tools keeps each UI unambiguous — this one only
 * creates, never offers a picker. Once the connection exists, its name and id are dispatched as a system message, so
 * the agent's next turn starts without the user having to write that they are done. While a reply is still running, the
 * message waits for it to end.
 */
const CreateConnectionMessage = ({data}: DataMessagePartProps<CreateConnectionDataI>) => {
    const [createdConnection, setCreatedConnection] = useState<{id: number; name: string} | undefined>();
    const [dialogOpen, setDialogOpen] = useState(false);

    const connectionAnnouncedRef = useRef(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const aui = useAui();

    const connectionTagsQueryResult = useGetConnectionTagsQuery();

    const queryClient = useQueryClient();

    const {
        data: componentDefinitions,
        error: componentDefinitionsError,
        isError: componentDefinitionsIsError,
        isLoading: componentDefinitionsLoading,
        refetch: refetchComponentDefinitions,
    } = useGetComponentDefinitionsQuery({
        connectionDefinitions: true,
    });

    const {data: targetComponentDefinition} = useGetComponentDefinitionQuery(
        {componentName: data.componentName, componentVersion: 1},
        Boolean(data.componentName)
    );

    const handleConnectionCreate = async (connectionId: number, connectionName: string) => {
        await queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});

        setCreatedConnection({id: connectionId, name: connectionName});
    };

    useEffect(() => {
        if (!createdConnection) {
            return;
        }

        const announceConnection = () => {
            if (connectionAnnouncedRef.current || aui.thread.getState().isRunning) {
                return;
            }

            connectionAnnouncedRef.current = true;

            aui.thread.append({
                content: [
                    {text: `User connected: ${createdConnection.name} (ID: ${createdConnection.id})`, type: 'text'},
                ],
                role: 'system',
            });
        };

        announceConnection();

        return aui.subscribe(announceConnection);
    }, [aui, createdConnection]);

    if (componentDefinitionsLoading) {
        return null;
    }

    if (componentDefinitionsIsError || !componentDefinitions) {
        return (
            <div className="mt-2 flex items-center gap-2">
                <span className="text-sm text-destructive">
                    Could not load component definitions
                    {componentDefinitionsError ? `: ${componentDefinitionsError.message}` : ''}.
                </span>

                <Button label="Retry" onClick={() => refetchComponentDefinitions()} variant="outline" />
            </div>
        );
    }

    if (createdConnection) {
        return (
            <div className="mt-2 flex items-center gap-2 text-sm">
                <CheckIcon className="size-4 text-content-success-primary" />

                <span>
                    Connection ready: <span className="font-medium">{createdConnection.name}</span>
                </span>
            </div>
        );
    }

    return (
        <div className="mt-2 flex w-full min-w-0 flex-col items-start gap-2">
            <p className="text-sm">To continue, connect your {data.componentLabel} account.</p>

            <Button label={`Connect ${data.componentLabel}`} onClick={() => setDialogOpen(true)} variant="outline" />

            {dialogOpen && (
                <ConnectionDialog
                    componentDefinition={targetComponentDefinition}
                    componentDefinitions={componentDefinitions}
                    connection={{environmentId: currentEnvironmentId, name: data.suggestedName} as Connection}
                    connectionTagsQueryKey={ConnectionKeys.connectionTags}
                    connectionsQueryKey={ConnectionKeys.connections}
                    onClose={() => setDialogOpen(false)}
                    onConnectionCreate={handleConnectionCreate}
                    useCreateConnectionMutation={useCreateConnectionMutation}
                    useGetConnectionTagsQuery={() => connectionTagsQueryResult}
                />
            )}
        </div>
    );
};

export default CreateConnectionMessage;

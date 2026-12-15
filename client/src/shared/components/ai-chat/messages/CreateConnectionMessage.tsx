import Button from '@/components/Button/Button';
import {useAiChatId} from '@/shared/components/ai-chat/aiChatIdContext';
import {
    CreatedConnectionI,
    aiChatPendingConnectionsStore,
} from '@/shared/components/ai-chat/stores/useAiChatPendingConnectionsStore';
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
import {useEffect, useId, useState} from 'react';

export interface CreateConnectionDataI {
    cardId?: string;
    componentLabel: string;
    componentName: string;
    kind: 'create-connection';
    suggestedName?: string;
}

interface CreateConnectionCardProps {
    cardKey: string;
    chatKey: string;
    data: CreateConnectionDataI;
}

/**
 * Renders the LLM's createConnection tool result as a single "Connect &lt;Component&gt;" button that opens
 * the ConnectionDialog. Companion to {@code SelectConnectionMessage} (the "pick an existing connection"
 * intent): splitting the two intents across separate tools keeps each UI unambiguous — this one only
 * creates, never offers a picker.
 */
const CreateConnectionMessage = ({data}: DataMessagePartProps<CreateConnectionDataI>) => {
    const instanceId = useId();

    const chatId = useAiChatId();

    const chatKey = chatId ?? instanceId;

    const cardKey = JSON.stringify([chatKey, data.cardId, data.componentName, data.suggestedName]);

    return <CreateConnectionCard cardKey={cardKey} chatKey={chatKey} data={data} key={cardKey} />;
};

const CreateConnectionCard = ({cardKey, chatKey, data}: CreateConnectionCardProps) => {
    const [createdConnection, setCreatedConnection] = useState<CreatedConnectionI | undefined>(
        () => aiChatPendingConnectionsStore.getState().pendingConnections[cardKey]
    );
    const [dialogOpen, setDialogOpen] = useState(false);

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
        const connection = {id: connectionId, name: connectionName};

        aiChatPendingConnectionsStore.getState().addPendingConnection(cardKey, {...connection, chatKey});

        await queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});

        setCreatedConnection(connection);
    };

    useEffect(() => {
        if (!createdConnection) {
            return;
        }

        const announceConnection = () => {
            if (aui.thread.getState().isRunning) {
                return;
            }

            const chatConnections = aiChatPendingConnectionsStore.getState().takePendingConnections(chatKey);

            if (chatConnections.length === 0) {
                return;
            }

            aui.thread.append({
                content: [
                    {
                        text: chatConnections.map(({id, name}) => `User connected: ${name} (ID: ${id})`).join('\n'),
                        type: 'text',
                    },
                ],
                role: 'system',
            });
        };

        announceConnection();

        return aui.subscribe(announceConnection);
    }, [aui, chatKey, createdConnection]);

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

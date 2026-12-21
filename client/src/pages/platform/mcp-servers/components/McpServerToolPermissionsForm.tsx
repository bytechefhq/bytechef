import McpToolPermissionsField from '@/shared/components/mcp-server/McpToolPermissionsField';
import {useMcpServerMcpClientToolsQuery} from '@/shared/middleware/graphql';
import {useCallback} from 'react';
import {UseFormReturn} from 'react-hook-form';

interface McpServerToolPermissionsFormProps {
    connectionId?: string | null;
    form: UseFormReturn<Record<string, unknown>>;
    isNew?: boolean;
    mcpServerId?: string;
}

const McpServerToolPermissionsForm = ({connectionId, form, isNew, mcpServerId}: McpServerToolPermissionsFormProps) => {
    const {data, error, isLoading} = useMcpServerMcpClientToolsQuery(
        {connectionId: connectionId ?? '', mcpServerId: mcpServerId ?? ''},
        {enabled: !!connectionId && !!mcpServerId, retry: false}
    );

    const handleChange = useCallback(
        (parameters: Record<string, unknown>) => form.reset(parameters, {keepDefaultValues: true}),
        [form]
    );

    return (
        <McpToolPermissionsField
            askAvailable={false}
            connectionId={connectionId}
            isNew={isNew}
            onChange={handleChange}
            parameters={form.watch()}
            query={{data: data?.mcpServerMcpClientTools, error, isLoading}}
        />
    );
};

export default McpServerToolPermissionsForm;

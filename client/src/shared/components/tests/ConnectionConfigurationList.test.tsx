import {Form} from '@/components/ui/form';
import {ConnectionI} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ConnectionConfigurationList from '@/shared/components/ConnectionConfigurationList';
import {ComponentConnection, Environment, Workflow} from '@/shared/middleware/platform/configuration';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {fireEvent, render, screen, within} from '@/shared/util/test-utils';
import {Control, FieldValues, useForm} from 'react-hook-form';
import {describe, expect, it, vi} from 'vitest';

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => ({data: {name: 'httpClient', title: 'HTTP Client'}}),
}));

const optionalComponentConnection: ComponentConnection = {
    componentName: 'httpClient',
    componentVersion: 1,
    key: 'httpClient_1',
    required: false,
    workflowNodeName: 'httpClient_1',
};

const workflow = {
    id: 'workflow-1',
    tasks: [{name: 'httpClient_1', type: 'httpClient/v1/get'}],
} as Workflow;

const connection: ConnectionI = {
    componentName: 'httpClient',
    connectionVersion: 1,
    environmentId: 1,
    id: 42,
    name: 'My HTTP Client connection',
    parameters: {},
};

interface ConnectionConfigurationListHarnessProps {
    componentConnection?: ComponentConnection;
    connections?: ConnectionI[];
    getCurrentConnectionId?: (index: number) => number | undefined;
    handleConnectionIdChange: (index: number, connectionId: number | undefined) => void;
}

const ConnectionConfigurationListHarness = ({
    componentConnection = optionalComponentConnection,
    connections,
    getCurrentConnectionId,
    handleConnectionIdChange,
}: ConnectionConfigurationListHarnessProps) => {
    const form = useForm<FieldValues>({defaultValues: {connections: [{}]}});

    return (
        <Form {...form}>
            <ConnectionConfigurationList
                componentConnections={[componentConnection]}
                connections={connections}
                control={form.control as Control<FieldValues>}
                getCurrentConnectionId={getCurrentConnectionId}
                handleConnectionIdChange={handleConnectionIdChange}
                workflow={workflow}
            />
        </Form>
    );
};

describe('ConnectionConfigurationList', () => {
    it('should label the connection with its workflow step name only', () => {
        render(<ConnectionConfigurationListHarness connections={[connection]} handleConnectionIdChange={vi.fn()} />);

        expect(screen.getByText('(httpClient_1)')).toBeInTheDocument();
        expect(screen.queryByText('(httpClient - httpClient_1)')).not.toBeInTheDocument();
    });

    it('should report a cleared connection as undefined rather than NaN', () => {
        const handleConnectionIdChange = vi.fn();

        render(
            <ConnectionConfigurationListHarness
                connections={[connection]}
                handleConnectionIdChange={handleConnectionIdChange}
            />
        );

        fireEvent.click(screen.getByRole('combobox'));

        fireEvent.click(screen.getByRole('option', {name: 'Select a connection...'}));

        expect(handleConnectionIdChange).toHaveBeenCalledWith(0, undefined);
    });

    it('should report a selected connection as its numeric id', () => {
        const handleConnectionIdChange = vi.fn();

        render(
            <ConnectionConfigurationListHarness
                connections={[connection]}
                handleConnectionIdChange={handleConnectionIdChange}
            />
        );

        fireEvent.click(screen.getByRole('combobox'));

        fireEvent.click(screen.getByRole('option', {name: /My HTTP Client connection/}));

        expect(handleConnectionIdChange).toHaveBeenCalledWith(0, 42);
    });

    it('should offer the cleared connection option even when no connection exists for the component', () => {
        const handleConnectionIdChange = vi.fn();

        render(
            <ConnectionConfigurationListHarness connections={[]} handleConnectionIdChange={handleConnectionIdChange} />
        );

        fireEvent.click(screen.getByRole('combobox'));

        fireEvent.click(screen.getByRole('option', {name: 'Select a connection...'}));

        expect(handleConnectionIdChange).toHaveBeenCalledWith(0, undefined);
    });

    it('should render while the connections are still loading', () => {
        render(<ConnectionConfigurationListHarness handleConnectionIdChange={vi.fn()} />);

        expect(screen.getByRole('combobox')).toBeInTheDocument();
    });

    it('should mark a required connection with an asterisk', () => {
        render(
            <ConnectionConfigurationListHarness
                componentConnection={{...optionalComponentConnection, required: true}}
                connections={[connection]}
                handleConnectionIdChange={vi.fn()}
            />
        );

        expect(screen.getByText('*')).toBeInTheDocument();
    });

    it('should warn that no connection exists only when the connection is required', () => {
        const {rerender} = render(
            <ConnectionConfigurationListHarness connections={[]} handleConnectionIdChange={vi.fn()} />
        );

        expect(screen.queryByText('No connections available')).not.toBeInTheDocument();

        rerender(
            <ConnectionConfigurationListHarness
                componentConnection={{...optionalComponentConnection, required: true}}
                connections={[]}
                handleConnectionIdChange={vi.fn()}
            />
        );

        expect(screen.getByText('No connections available')).toBeInTheDocument();
    });

    it('should not mark an optional connection with an asterisk', () => {
        render(<ConnectionConfigurationListHarness connections={[connection]} handleConnectionIdChange={vi.fn()} />);

        expect(screen.queryByText('*')).not.toBeInTheDocument();
    });

    it('should push the environment badge of the selected connection to the right edge', () => {
        environmentStore.setState({environments: [{id: 1, name: 'DEVELOPMENT'} as Environment]});

        render(
            <ConnectionConfigurationListHarness
                connections={[connection]}
                getCurrentConnectionId={() => 42}
                handleConnectionIdChange={vi.fn()}
            />
        );

        const combobox = screen.getByRole('combobox');

        expect(within(combobox).getByText('My HTTP Client connection')).toHaveClass('flex-1');
        expect(within(combobox).getByText('DEVELOPMENT')).toBeInTheDocument();
    });

    it('should label a subflow node with the label from its own subflow, not from the parent workflow', () => {
        const parentWorkflow = {
            id: 'parent-workflow',
            tasks: [
                {label: 'Post to INKA', name: 'httpClient_1', type: 'httpClient/v1/post'},
                {name: 'subflow_1', type: 'subflow/v1/call'},
            ],
        } as Workflow;

        const subflowWorkflow = {
            id: 'subflow-workflow',
            label: 'Nested subflow',
            tasks: [{label: 'Call echo', name: 'httpClient_1', type: 'httpClient/v1/get'}],
            workflowUuid: 'subflow-uuid',
        } as Workflow;

        const nestedSubflowWorkflow = {
            id: 'nested-subflow-workflow',
            label: 'Deeper subflow',
            tasks: [{name: 'httpClient_1', type: 'httpClient/v1/get'}],
            workflowUuid: 'nested-subflow-uuid',
        } as Workflow;

        const componentConnections: ComponentConnection[] = [
            optionalComponentConnection,
            {
                ...optionalComponentConnection,
                subflowWorkflowUuid: 'subflow-uuid',
                subflowWorkflowUuidPath: ['subflow-uuid'],
            },
            {
                ...optionalComponentConnection,
                subflowWorkflowUuid: 'nested-subflow-uuid',
                subflowWorkflowUuidPath: ['subflow-uuid', 'nested-subflow-uuid'],
            },
        ];

        const SubflowHarness = () => {
            const form = useForm<FieldValues>({defaultValues: {connections: [{}, {}, {}]}});

            return (
                <Form {...form}>
                    <ConnectionConfigurationList
                        componentConnections={componentConnections}
                        connections={[connection]}
                        control={form.control as Control<FieldValues>}
                        handleConnectionIdChange={vi.fn()}
                        subflowWorkflows={[subflowWorkflow, nestedSubflowWorkflow]}
                        workflow={parentWorkflow}
                    />
                </Form>
            );
        };

        render(<SubflowHarness />);

        expect(screen.getAllByText('Post to INKA')).toHaveLength(1);
        expect(screen.getByText('Call echo')).toBeInTheDocument();
        expect(screen.getByText('HTTP Client Connection')).toBeInTheDocument();
    });
});

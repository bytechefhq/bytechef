import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import AgentToolsCard from '../AgentToolsCard';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
});

const {
    addAgentElementMutate,
    agentMcpClientToolsQuery,
    configDialog,
    deleteAgentElementMutate,
    getComponentDefinitionQuery,
    getComponentDefinitionsQuery,
    getRootComponentClusterElementDefinitions,
    getWorkspaceConnectionsQuery,
    invalidateAgentQueriesMock,
    mcpServerCatalogTab,
    mutationOptions,
    toastErrorMock,
    toastWarningMock,
    toolSeeding,
    updateAgentElementMutate,
    updateAgentElementMutateAsync,
} = vi.hoisted(() => ({
    addAgentElementMutate: vi.fn(),
    agentMcpClientToolsQuery: vi.fn(),
    configDialog: {props: {} as Record<string, unknown>},
    deleteAgentElementMutate: vi.fn(),
    getComponentDefinitionQuery: vi.fn().mockReturnValue({data: undefined}),
    getComponentDefinitionsQuery: vi.fn().mockReturnValue({data: []}),
    getRootComponentClusterElementDefinitions: vi.fn().mockReturnValue({data: []}),
    getWorkspaceConnectionsQuery: vi.fn().mockReturnValue({data: []}),
    invalidateAgentQueriesMock: vi.fn(),
    mcpServerCatalogTab: vi.fn().mockReturnValue({catalogEntries: [], isMcpServerToolsTabEnabled: false}),
    mutationOptions: {} as Record<string, {onError: (error: unknown) => void; onSuccess: () => void}>,
    toastErrorMock: vi.fn(),
    toastWarningMock: vi.fn(),
    toolSeeding: vi.fn(),
    updateAgentElementMutate: vi.fn(),
    updateAgentElementMutateAsync: vi.fn(),
}));

interface MockConfigDialogPropsI {
    initialValues?: {connectionId?: number | null; parameters: Record<string, unknown>};
    onClose: () => void;
    onSubmit: (values: {connectionId: number | null; parameters: object}) => void;
    picker?: ReactNode;
    renderProperties?: (props: {
        connectionId?: number;
        onChange: (parameters: Record<string, unknown>) => void;
        parameters: Record<string, unknown>;
    }) => ReactNode;
    submitLabel?: string;
    target?: {clusterElementName: string; componentName: string; componentVersion: number; title?: string} | null;
    title?: string;
}

vi.mock('@/shared/components/component-config/ComponentConfigDialog', async () => {
    const {useState} = await import('react');

    const MockConfigDialog = (props: MockConfigDialogPropsI) => {
        const {initialValues, onClose, onSubmit, picker, renderProperties, submitLabel, target, title} = props;

        const [changedParameters, setChangedParameters] = useState<Record<string, unknown>>();
        const [connectionId, setConnectionId] = useState(4);

        const parameters = changedParameters ?? initialValues?.parameters ?? {};

        configDialog.props = {...props};

        return (
            <div aria-label={title ?? 'Configure'} data-testid="component-config-dialog" role="dialog">
                {picker}

                {target && (
                    <span>{`${target.componentName}:${target.componentVersion}:${target.clusterElementName}`}</span>
                )}

                {target?.title && <span>{`title:${target.title}`}</span>}

                {initialValues && <span>{JSON.stringify(initialValues)}</span>}

                {renderProperties?.({connectionId, onChange: setChangedParameters, parameters})}

                {renderProperties && (
                    <button onClick={() => setConnectionId(5)} type="button">
                        Change connection
                    </button>
                )}

                <button
                    onClick={() => {
                        if (renderProperties) {
                            onSubmit({connectionId, parameters});

                            return;
                        }

                        onSubmit(
                            submitLabel
                                ? {connectionId: null, parameters: {}}
                                : {connectionId: 9, parameters: {amount: 250}}
                        );
                    }}
                    type="button"
                >
                    {submitLabel ?? 'Save'}
                </button>

                <button onClick={onClose} type="button">
                    Cancel
                </button>
            </div>
        );
    };

    return {default: MockConfigDialog};
});

vi.mock('@/shared/components/mcp-server/hooks/useMcpServerCatalogTab', () => ({default: mcpServerCatalogTab}));

vi.mock('@/pages/platform/mcp-servers/hooks/useMcpToolSeeding', () => ({default: toolSeeding}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector) => selector({currentWorkspaceId: 7})),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector) => selector({currentEnvironmentId: 123})),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: getWorkspaceConnectionsQuery,
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: getComponentDefinitionsQuery,
}));

vi.mock('@/shared/queries/platform/clusterElementDefinitions.queries', () => ({
    useGetRootComponentClusterElementDefinitions: getRootComponentClusterElementDefinitions,
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: getComponentDefinitionQuery,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentElementMutation: (options: never) => {
        mutationOptions.add = options;

        return {isPending: false, mutate: addAgentElementMutate};
    },
    useAiAgentMcpClientToolsQuery: agentMcpClientToolsQuery,
    useDeleteAiAgentElementMutation: (options: never) => {
        mutationOptions.delete = options;

        return {isPending: false, mutate: deleteAgentElementMutate};
    },
    useUpdateAiAgentElementMutation: (options: never) => {
        mutationOptions.update = options;

        return {isPending: false, mutate: updateAgentElementMutate, mutateAsync: updateAgentElementMutateAsync};
    },
}));

vi.mock('@/pages/automation/agents/utils/invalidateAgentQueries', () => ({default: invalidateAgentQueriesMock}));

vi.mock('sonner', () => ({toast: {error: toastErrorMock, warning: toastWarningMock}}));

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>{ui}</TooltipProvider>
        </QueryClientProvider>
    );
};

const seeding = (
    aiValuesByTool: Record<string, Record<string, string>> = {},
    waitForSeeding: () => Promise<Record<string, Record<string, string>>> = async () => aiValuesByTool,
    failedSeedKeys: string[] = []
) => ({aiValuesByTool, getFailedSeedKeys: () => failedSeedKeys, waitForSeeding});

const toolElement = {
    connectionId: null,
    id: 'tool-1',
    kind: 'TOOL',
    parameters: {actionName: 'createRefund', componentName: 'stripe', componentVersion: 1, parameters: {amount: 100}},
    position: 0,
    referenceId: null,
};

beforeEach(() => {
    addAgentElementMutate.mockReset();
    agentMcpClientToolsQuery.mockReset().mockReturnValue({data: undefined, error: null, isLoading: false});
    configDialog.props = {};
    mcpServerCatalogTab.mockReset().mockReturnValue({catalogEntries: [], isMcpServerToolsTabEnabled: false});
    deleteAgentElementMutate.mockReset();
    updateAgentElementMutate.mockReset();
    updateAgentElementMutateAsync.mockReset().mockResolvedValue({});
    invalidateAgentQueriesMock.mockReset();
    toastErrorMock.mockReset();
    toastWarningMock.mockReset();
    toolSeeding.mockReset().mockReturnValue(seeding());
    getComponentDefinitionQuery.mockReset().mockReturnValue({data: undefined});
    getComponentDefinitionsQuery.mockReset().mockReturnValue({data: []});
    getRootComponentClusterElementDefinitions.mockReset().mockReturnValue({data: []});
    getWorkspaceConnectionsQuery.mockReset().mockReturnValue({data: []});
});

const componentDefinitions = [
    {actionsCount: 3, description: 'Payments', icon: null, name: 'stripe', title: 'Stripe', version: 1},
    {actionsCount: 2, description: 'Messaging', icon: null, name: 'slack', title: 'Slack', version: 1},
    {actionsCount: 4, description: 'Actions but no tools', icon: null, name: 'accelo', title: 'Accelo', version: 1},
];

const agentTools = [
    {
        componentName: 'stripe',
        componentVersion: 1,
        description: 'Refunds a charge.',
        name: 'createRefund',
        outputDefined: false,
        title: 'Create Refund',
    },
    {
        componentName: 'stripe',
        componentVersion: 1,
        description: 'Never hand-picked.',
        name: 'skillsTool',
        outputDefined: false,
        title: 'Skills',
    },
    {
        componentName: 'slack',
        componentVersion: 1,
        description: 'Posts a message.',
        name: 'sendMessage',
        outputDefined: false,
        title: 'Send Message',
    },
];

describe('AgentToolsCard', () => {
    const openPicker = async (user: ReturnType<typeof userEvent.setup>) => {
        getComponentDefinitionsQuery.mockReturnValue({data: componentDefinitions});
        getRootComponentClusterElementDefinitions.mockReturnValue({data: agentTools});

        wrap(<AgentToolsCard agentId="agent-1" elements={[]} />);

        await user.click(screen.getByRole('button', {name: 'Add tool'}));
    };

    it('offers only tool-bearing components in the component combobox', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        await openPicker(user);

        await user.click(screen.getByRole('combobox', {name: /component/i}));

        expect(await screen.findByText('Stripe')).toBeInTheDocument();
        expect(screen.getByText('Slack')).toBeInTheDocument();

        expect(screen.queryByText('Accelo')).not.toBeInTheDocument();
    });

    it('shows a chosen component tools, minus skillsTool, and adds the picked one', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        await openPicker(user);

        await user.click(screen.getByRole('combobox', {name: /component/i}));
        await user.click(await screen.findByText('Stripe'));

        await user.click(screen.getByRole('combobox', {name: /tool/i}));

        expect(await screen.findByText('Create Refund')).toBeInTheDocument();
        expect(screen.queryByText('Skills')).not.toBeInTheDocument();

        await user.click(screen.getByText('Create Refund'));
        await user.click(screen.getByRole('button', {name: 'Add'}));

        expect(addAgentElementMutate).toHaveBeenCalledWith({
            input: {
                agentId: 'agent-1',
                connectionId: null,
                kind: 'TOOL',
                parameters: {
                    actionName: 'createRefund',
                    componentName: 'stripe',
                    componentVersion: 1,
                    parameters: {},
                },
            },
        });
    });

    it('clears the chosen tool when a different component is picked', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        await openPicker(user);

        await user.click(screen.getByRole('combobox', {name: /component/i}));
        await user.click(await screen.findByText('Stripe'));

        await user.click(screen.getByRole('combobox', {name: /tool/i}));
        await user.click(await screen.findByText('Create Refund'));

        await user.click(screen.getByRole('combobox', {name: /component/i}));
        await user.click(await screen.findByText('Slack'));

        await user.click(screen.getByRole('button', {name: 'Add'}));

        expect(addAgentElementMutate).not.toHaveBeenCalled();
    });

    it('sends the full existing parameters map plus requiresApproval: true when the switch is turned on', async () => {
        const user = userEvent.setup();

        wrap(<AgentToolsCard agentId="agent-1" elements={[toolElement]} />);

        const row = screen.getByRole('listitem', {name: 'stripe / createRefund'});

        await user.click(within(row).getByRole('switch', {name: 'Requires approval'}));

        expect(updateAgentElementMutate).toHaveBeenCalledWith({
            input: {
                id: 'tool-1',
                parameters: {
                    actionName: 'createRefund',
                    componentName: 'stripe',
                    componentVersion: 1,
                    parameters: {amount: 100},
                    requiresApproval: true,
                },
            },
        });
    });

    it('hides configure on a tool whose component is a cluster root, keeping delete available', () => {
        getComponentDefinitionQuery.mockReturnValue({
            data: {clusterRoot: true, name: 'aiAgent', title: 'AI Agent', version: 1},
        });

        wrap(
            <AgentToolsCard
                agentId="agent-1"
                elements={[
                    {
                        ...toolElement,
                        parameters: {actionName: 'chat', componentName: 'aiAgent', componentVersion: 1},
                    },
                ]}
            />
        );

        const row = screen.getByRole('listitem', {name: 'aiAgent / chat'});

        expect(within(row).queryByRole('button', {name: 'Configure tool'})).not.toBeInTheDocument();
        expect(within(row).getByLabelText('Configure on the workflow canvas')).toBeInTheDocument();
        expect(within(row).getByRole('button', {name: 'Delete tool'})).toBeInTheDocument();
    });

    it('offers configure on a tool whose component is not a cluster root', () => {
        getComponentDefinitionQuery.mockReturnValue({
            data: {clusterRoot: false, name: 'stripe', title: 'Stripe', version: 1},
        });

        wrap(<AgentToolsCard agentId="agent-1" elements={[toolElement]} />);

        const row = screen.getByRole('listitem', {name: 'stripe / createRefund'});

        expect(within(row).getByRole('button', {name: 'Configure tool'})).toBeInTheDocument();
    });

    it('drops requiresApproval from the parameters map when the switch is turned off', async () => {
        const user = userEvent.setup();

        wrap(
            <AgentToolsCard
                agentId="agent-1"
                elements={[{...toolElement, parameters: {...toolElement.parameters, requiresApproval: true}}]}
            />
        );

        const row = screen.getByRole('listitem', {name: 'stripe / createRefund'});

        await user.click(within(row).getByRole('switch', {name: 'Requires approval'}));

        expect(updateAgentElementMutate).toHaveBeenCalledWith({
            input: {
                id: 'tool-1',
                parameters: {
                    actionName: 'createRefund',
                    componentName: 'stripe',
                    componentVersion: 1,
                    parameters: {amount: 100},
                },
            },
        });
    });

    it('shows the empty state when the agent has no tools', () => {
        wrap(<AgentToolsCard agentId="agent-1" elements={[]} />);

        expect(screen.getByText('No tools added yet.')).toBeInTheDocument();
    });

    it('lets the model supply the empty required inputs of a tool it calls', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        toolSeeding.mockReturnValue(seeding({createRefund: {amount: "=fromAi('amount')"}}));

        await openPicker(user);

        await user.click(screen.getByRole('combobox', {name: /component/i}));
        await user.click(await screen.findByText('Stripe'));

        await user.click(screen.getByRole('combobox', {name: /tool/i}));
        await user.click(await screen.findByText('Create Refund'));

        expect(toolSeeding).toHaveBeenLastCalledWith({
            componentName: 'stripe',
            componentVersion: 1,
            newToolNames: ['createRefund'],
            seedOptionsInputs: true,
        });
        expect(screen.getByText(`{"parameters":{"amount":"=fromAi('amount')"}}`)).toBeInTheDocument();
    });

    const addRefundTool = async (user: ReturnType<typeof userEvent.setup>) => {
        await openPicker(user);

        await user.click(screen.getByRole('combobox', {name: /component/i}));
        await user.click(await screen.findByText('Stripe'));

        await user.click(screen.getByRole('combobox', {name: /tool/i}));
        await user.click(await screen.findByText('Create Refund'));

        await user.click(screen.getByRole('button', {name: 'Add'}));
    };

    it('waits for the inputs of the model when the tool is added before they are loaded', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        toolSeeding.mockReturnValue(seeding({}, async () => ({createRefund: {amount: "=fromAi('amount')"}})));

        await addRefundTool(user);

        await waitFor(() => {
            expect(addAgentElementMutate).toHaveBeenCalledWith({
                input: expect.objectContaining({
                    parameters: expect.objectContaining({parameters: {amount: "=fromAi('amount')"}}),
                }),
            });
        });
        expect(toastWarningMock).not.toHaveBeenCalled();
    });

    it('says so when the inputs of the model could not be loaded', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        toolSeeding.mockReturnValue(seeding({}, async () => ({}), ['createRefund']));

        await addRefundTool(user);

        await waitFor(() => {
            expect(toastWarningMock).toHaveBeenCalledWith(
                "Couldn't load the settings of Create Refund",
                expect.anything()
            );
        });
        expect(addAgentElementMutate).toHaveBeenCalledTimes(1);
    });

    it('lets the model supply the empty required inputs of a tool that is configured', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        getRootComponentClusterElementDefinitions.mockImplementation((_parameters, enabled = true) => ({
            data: enabled ? agentTools : undefined,
        }));

        wrap(<AgentToolsCard agentId="agent-1" elements={[toolElement]} />);

        await user.click(screen.getByRole('button', {name: 'Configure tool'}));

        expect(toolSeeding).toHaveBeenLastCalledWith(expect.objectContaining({newToolNames: ['createRefund']}));
    });

    it('leaves the settings of a tools provider to the user', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        getRootComponentClusterElementDefinitions.mockReturnValue({data: [{...agentTools[0], toolsProvider: true}]});

        wrap(<AgentToolsCard agentId="agent-1" elements={[toolElement]} />);

        getComponentDefinitionQuery.mockReturnValue({data: {clusterRoot: false, name: 'stripe', version: 1}});

        await user.click(screen.getByRole('button', {name: 'Configure tool'}));

        expect(toolSeeding).toHaveBeenLastCalledWith(expect.objectContaining({newToolNames: []}));
    });

    it('titles the configure dialog with the tool title', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        getRootComponentClusterElementDefinitions.mockReturnValue({data: agentTools});

        wrap(<AgentToolsCard agentId="agent-1" elements={[toolElement]} />);

        await user.click(screen.getByRole('button', {name: 'Configure tool'}));

        expect(screen.getByText('title:Create Refund')).toBeInTheDocument();
    });

    it('does not title the configure dialog with the internal tool name while the tools load', async () => {
        getRootComponentClusterElementDefinitions.mockReturnValue({data: undefined, isLoading: true});

        wrap(<AgentToolsCard agentId="1" elements={[toolElement] as never} />);

        await userEvent.click(screen.getByRole('button', {name: /configure/i}));

        expect(screen.getByText('title:tool')).toBeInTheDocument();
    });

    it('closes the add dialog without adding anything when it is cancelled', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        await openPicker(user);

        await user.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(screen.queryByRole('dialog', {name: 'Add Tool'})).not.toBeInTheDocument();
        expect(addAgentElementMutate).not.toHaveBeenCalled();
    });

    it('refreshes the agent and closes the add dialog once the tool is added', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        await openPicker(user);

        act(() => {
            mutationOptions.add.onSuccess();
        });

        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
        expect(screen.queryByRole('dialog', {name: 'Add Tool'})).not.toBeInTheDocument();
    });

    it('deletes a tool from its row and refreshes the agent', async () => {
        const user = userEvent.setup();

        wrap(<AgentToolsCard agentId="agent-1" elements={[toolElement]} />);

        await user.click(screen.getByRole('button', {name: 'Delete tool'}));

        expect(deleteAgentElementMutate).toHaveBeenCalledWith({id: 'tool-1'});

        mutationOptions.delete.onSuccess();
        mutationOptions.update.onSuccess();

        expect(invalidateAgentQueriesMock).toHaveBeenCalledTimes(2);
    });

    it('opens the configure dialog with the stored values and saves the new connection and properties', async () => {
        const user = userEvent.setup();

        getComponentDefinitionQuery.mockReturnValue({
            data: {clusterRoot: false, name: 'stripe', title: 'Stripe', version: 1},
        });

        wrap(<AgentToolsCard agentId="agent-1" elements={[{...toolElement, connectionId: 4} as never]} />);

        await user.click(screen.getByRole('button', {name: 'Configure tool'}));

        const dialog = screen.getByRole('dialog');

        expect(within(dialog).getByText('stripe:1:createRefund')).toBeInTheDocument();
        expect(within(dialog).getByText('{"connectionId":4,"parameters":{"amount":100}}')).toBeInTheDocument();

        await user.click(within(dialog).getByRole('button', {name: 'Save'}));

        expect(updateAgentElementMutateAsync).toHaveBeenCalledWith({
            input: {
                connectionId: 9,
                id: 'tool-1',
                parameters: {
                    actionName: 'createRefund',
                    componentName: 'stripe',
                    componentVersion: 1,
                    parameters: {amount: 250},
                },
            },
        });

        await waitFor(() => {
            expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        });
    });

    it('keeps a model-filled input listed only while it has no value', async () => {
        const user = userEvent.setup();

        getComponentDefinitionQuery.mockReturnValue({data: {clusterRoot: false, name: 'stripe', version: 1}});

        wrap(
            <AgentToolsCard
                agentId="agent-1"
                elements={[
                    {
                        ...toolElement,
                        parameters: {
                            ...toolElement.parameters,
                            modelFilledInputs: ['amount', 'reason'],
                            parameters: {},
                        },
                    },
                ]}
            />
        );

        await user.click(screen.getByRole('button', {name: 'Configure tool'}));
        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(updateAgentElementMutateAsync).toHaveBeenCalledWith({
            input: expect.objectContaining({
                parameters: {
                    actionName: 'createRefund',
                    componentName: 'stripe',
                    componentVersion: 1,
                    modelFilledInputs: ['reason'],
                    parameters: {amount: 250},
                },
            }),
        });
    });

    it('closes the configure dialog without saving when it is cancelled', async () => {
        const user = userEvent.setup();

        getComponentDefinitionQuery.mockReturnValue({
            data: {clusterRoot: false, name: 'stripe', title: 'Stripe', version: 1},
        });

        wrap(<AgentToolsCard agentId="agent-1" elements={[toolElement]} />);

        await user.click(screen.getByRole('button', {name: 'Configure tool'}));
        await user.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(updateAgentElementMutateAsync).not.toHaveBeenCalled();
    });

    it('shows the error of a failed tool change, or a generic message', () => {
        wrap(<AgentToolsCard agentId="agent-1" elements={[]} />);

        mutationOptions.add.onError(new Error('Tool not found'));
        mutationOptions.add.onError('boom');
        mutationOptions.delete.onError('boom');
        mutationOptions.update.onError('boom');

        expect(toastErrorMock).toHaveBeenCalledWith('Tool not found');
        expect(toastErrorMock).toHaveBeenCalledWith('Failed to add the tool.');
        expect(toastErrorMock).toHaveBeenCalledWith('Failed to remove the tool.');
        expect(toastErrorMock).toHaveBeenCalledWith('Failed to update the tool.');
    });

    describe('MCP servers', () => {
        const CATALOG_ENTRIES = [
            {
                component: 'notion',
                description: 'Notion pages',
                slug: 'notion',
                title: 'Notion',
                url: 'https://mcp.notion.com/mcp',
            },
        ];

        const mcpClientDefinition = {
            actionsCount: 0,
            description: 'MCP servers',
            icon: null,
            name: 'mcpClient',
            title: 'MCP Client',
            version: 1,
        };

        const mcpToolsDefinition = {
            componentName: 'mcpClient',
            componentVersion: 1,
            description: 'The tools of an MCP server.',
            name: 'mcpTools',
            outputDefined: false,
            title: 'MCP Server Tools',
            toolsProvider: true,
        };

        const openAddDialog = async (user: ReturnType<typeof userEvent.setup>, catalogEntries = CATALOG_ENTRIES) => {
            getComponentDefinitionsQuery.mockReturnValue({data: [...componentDefinitions, mcpClientDefinition]});
            getRootComponentClusterElementDefinitions.mockReturnValue({data: [...agentTools, mcpToolsDefinition]});
            mcpServerCatalogTab.mockReturnValue({
                catalogEntries,
                isMcpServerToolsTabEnabled: catalogEntries.length > 0,
            });

            wrap(<AgentToolsCard agentId="agent-1" elements={[]} />);

            await user.click(screen.getByRole('button', {name: 'Add tool'}));
        };

        const pickServer = async (user: ReturnType<typeof userEvent.setup>, title: string) => {
            await user.click(screen.getByRole('tab', {name: 'MCP servers'}));
            await user.click(screen.getByText(title));
        };

        const expectPlainComponentDialog = async (user: ReturnType<typeof userEvent.setup>) => {
            expect(screen.getByRole('tab', {name: 'Components'})).toHaveAttribute('data-state', 'active');

            await user.click(screen.getByRole('combobox', {name: /component/i}));
            await user.click(await screen.findByText('Stripe'));
            await user.click(screen.getByRole('combobox', {name: /tool/i}));
            await user.click(await screen.findByText('Create Refund'));

            expect(screen.getByText('stripe:1:createRefund')).toBeInTheDocument();
            expect(configDialog.props.connectionFilter).toBeUndefined();
            expect(configDialog.props.connectionPrefillValue).toBeUndefined();
            expect(configDialog.props.connectionRequired).toBeFalsy();
            expect(configDialog.props.selectionKey).toBeUndefined();
        };

        it('shows no tabs and offers MCP Client as a component without a catalog', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            await openAddDialog(user, []);

            expect(screen.queryByRole('tab')).not.toBeInTheDocument();

            await user.click(screen.getByRole('combobox', {name: /component/i}));

            expect(await screen.findByText('MCP Client')).toBeInTheDocument();
        });

        it('shows both tabs and leaves MCP Client out of the components with a catalog', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            await openAddDialog(user);

            expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Components', 'MCP servers']);

            await user.click(screen.getByRole('combobox', {name: /component/i}));

            expect(await screen.findByText('Stripe')).toBeInTheDocument();
            expect(screen.queryByText('MCP Client')).not.toBeInTheDocument();
        });

        const mcpTools = [
            {name: 'search', readOnly: true},
            {name: 'send', readOnly: false},
        ];

        it('adds a picked server with the permissions of a new one', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            agentMcpClientToolsQuery.mockReturnValue({
                data: {aiAgentMcpClientTools: mcpTools},
                error: null,
                isLoading: false,
            });

            await openAddDialog(user);
            await pickServer(user, 'Notion');

            await user.click(screen.getByRole('button', {name: 'Add'}));

            expect(addAgentElementMutate).toHaveBeenCalledWith({
                input: {
                    agentId: 'agent-1',
                    connectionId: 4,
                    kind: 'TOOL',
                    parameters: {
                        actionName: 'mcpTools',
                        componentName: 'mcpClient',
                        componentVersion: 1,
                        parameters: {
                            knownReadOnlyTools: ['search'],
                            readOnlyToolsPermission: 'allow',
                            toolFilterType: 'permissions',
                            writeToolsPermission: 'ask',
                        },
                    },
                },
            });
        });

        describe('permissions of a saved server', () => {
            const openConfigureDialog = async (
                user: ReturnType<typeof userEvent.setup>,
                {gate = false, requiresApproval = false} = {}
            ) => {
                agentMcpClientToolsQuery.mockReturnValue({
                    data: {aiAgentMcpClientTools: mcpTools},
                    error: null,
                    isLoading: false,
                });

                wrap(
                    <AgentToolsCard
                        agentId="agent-1"
                        elements={[
                            {
                                ...toolElement,
                                connectionId: '4',
                                parameters: {
                                    actionName: 'mcpTools',
                                    componentName: 'mcpClient',
                                    componentVersion: 1,
                                    parameters: {toolFilterType: 'all'},
                                    ...(requiresApproval ? {requiresApproval} : {}),
                                },
                            },
                            ...(gate ? [{...toolElement, id: 'gate-1', kind: 'APPROVAL_GATE', parameters: null}] : []),
                        ]}
                    />
                );

                await user.click(screen.getByRole('button', {name: 'Configure tool'}));
            };

            const savedParameters = () => updateAgentElementMutateAsync.mock.lastCall![0].input.parameters;

            it('saves an older server as it was when nothing is changed', async () => {
                const user = userEvent.setup({pointerEventsCheck: 0});

                await openConfigureDialog(user, {gate: true, requiresApproval: true});
                await user.click(screen.getByRole('button', {name: 'Save'}));

                expect(savedParameters()).toEqual({
                    actionName: 'mcpTools',
                    componentName: 'mcpClient',
                    componentVersion: 1,
                    parameters: {toolFilterType: 'all'},
                    requiresApproval: true,
                });
            });

            it.each([
                {expected: 'ask', gate: true, requiresApproval: true},
                {expected: 'allow', gate: false, requiresApproval: true},
                {expected: 'allow', gate: true, requiresApproval: false},
            ])(
                'converts to $expected with the switch $requiresApproval and tool approval $gate',
                async ({expected, gate, requiresApproval}) => {
                    const user = userEvent.setup({pointerEventsCheck: 0});

                    await openConfigureDialog(user, {gate, requiresApproval});
                    await user.click(screen.getByRole('button', {name: 'Set permissions per tool'}));
                    await user.click(screen.getByRole('button', {name: 'Save'}));

                    expect(savedParameters()).toEqual({
                        actionName: 'mcpTools',
                        componentName: 'mcpClient',
                        componentVersion: 1,
                        parameters: {
                            knownReadOnlyTools: ['search'],
                            readOnlyToolsPermission: expected,
                            toolFilterType: 'permissions',
                            toolPermissions: {},
                            writeToolsPermission: expected,
                        },
                    });
                }
            );

            it('lists the tools of the chosen connection', async () => {
                const user = userEvent.setup({pointerEventsCheck: 0});

                await openConfigureDialog(user);

                expect(agentMcpClientToolsQuery).toHaveBeenLastCalledWith(
                    {agentId: 'agent-1', connectionId: '4'},
                    expect.objectContaining({enabled: true})
                );

                await user.click(screen.getByRole('button', {name: 'Change connection'}));

                expect(agentMcpClientToolsQuery).toHaveBeenLastCalledWith(
                    {agentId: 'agent-1', connectionId: '5'},
                    expect.objectContaining({enabled: true})
                );
            });
        });

        it('narrows and prefills the connection of a picked server', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            await openAddDialog(user);
            await pickServer(user, 'Notion');

            expect(configDialog.props).toMatchObject({
                connectionPrefillValue: 'notion',
                connectionRequired: true,
                selectionKey: 'notion',
                size: 'lg',
            });

            const connectionFilter = configDialog.props.connectionFilter as (connection: object) => boolean;

            expect(connectionFilter({connectionParameters: {url: 'https://mcp.notion.com/mcp/'}})).toBe(true);
            expect(connectionFilter({connectionParameters: {url: 'https://mcp.linear.app/mcp'}})).toBe(false);
        });

        it('offers every MCP Client connection for a custom server', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            await openAddDialog(user);
            await pickServer(user, 'Custom MCP server');

            expect(screen.getByText('Custom MCP server')).toBeInTheDocument();
            expect(screen.getByText('mcpClient:1:mcpTools')).toBeInTheDocument();
            expect(configDialog.props.connectionFilter).toBeUndefined();
            expect(configDialog.props.connectionPrefillValue).toBeUndefined();
            expect(configDialog.props).toMatchObject({connectionRequired: true, selectionKey: 'custom-mcp-server'});
        });

        it('returns to the server list on Change', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            await openAddDialog(user);
            await pickServer(user, 'Notion');

            expect(screen.queryByPlaceholderText('Search MCP servers by name...')).not.toBeInTheDocument();

            await user.click(screen.getByRole('button', {name: 'Change'}));

            expect(screen.getByPlaceholderText('Search MCP servers by name...')).toBeInTheDocument();
            expect(configDialog.props.target).toBeNull();
        });

        it('forgets the picked server when the dialog is cancelled and reopened', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            await openAddDialog(user);
            await pickServer(user, 'Notion');

            await user.click(screen.getByRole('button', {name: 'Cancel'}));
            await user.click(screen.getByRole('button', {name: 'Add tool'}));

            await expectPlainComponentDialog(user);
        });

        it('forgets the picked server once it is added', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            await openAddDialog(user);
            await pickServer(user, 'Notion');

            act(() => mutationOptions.add.onSuccess());

            await user.click(screen.getByRole('button', {name: 'Add tool'}));

            await expectPlainComponentDialog(user);
        });

        describe('tool rows', () => {
            const renderRow = (connectionId: string) => {
                getComponentDefinitionQuery.mockReturnValue({data: mcpClientDefinition});
                getWorkspaceConnectionsQuery.mockReturnValue({
                    data: [
                        {connectionParameters: {url: 'https://mcp.notion.com/mcp'}, id: 4, name: 'Team Notion'},
                        {connectionParameters: {url: 'https://mcp.example.com'}, id: 5, name: 'Team Internal'},
                    ],
                });
                mcpServerCatalogTab.mockReturnValue({
                    catalogEntries: CATALOG_ENTRIES,
                    isMcpServerToolsTabEnabled: true,
                });

                wrap(
                    <AgentToolsCard
                        agentId="agent-1"
                        elements={[
                            {
                                ...toolElement,
                                connectionId,
                                parameters: {actionName: 'mcpTools', componentName: 'mcpClient', componentVersion: 1},
                            },
                        ]}
                    />
                );
            };

            it('names the server and the connection of a catalog server', () => {
                renderRow('4');

                expect(screen.getByRole('listitem', {name: 'Notion / Team Notion'})).toHaveTextContent(
                    'Notion / Team Notion'
                );
            });

            it('names the connection of a server outside the catalog', () => {
                renderRow('5');

                const row = screen.getByRole('listitem', {name: 'Team Internal'});

                expect(within(row).getByText('Team Internal')).toBeInTheDocument();
                expect(row).not.toHaveTextContent('/');
            });

            it('falls back to the component when the connection is not in the list', () => {
                renderRow('99');

                expect(screen.getByRole('listitem', {name: 'mcpClient / mcpTools'})).toHaveTextContent('MCP Client');
            });
        });
    });
});

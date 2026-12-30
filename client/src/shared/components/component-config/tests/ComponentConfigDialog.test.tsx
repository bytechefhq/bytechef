import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {Control} from 'react-hook-form';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import ComponentConfigDialog, {ComponentConfigDialogTargetI} from '../ComponentConfigDialog';

type ComponentConfigDialogPropsType = Parameters<typeof ComponentConfigDialog>[0];

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
});

const {CLUSTER_ELEMENT_DEFINITION_RESULT, EMPTY_LIST_RESULT, EMPTY_RESULT, mutable} = vi.hoisted(() => ({
    CLUSTER_ELEMENT_DEFINITION_RESULT: {
        data: {
            clusterElementDefinition: {
                properties: [
                    {defaultValue: 'gpt-3.5-turbo-0125', name: 'model', type: 'STRING'},
                    {name: 'temperature', numberDefaultValue: 0.7, type: 'NUMBER'},
                ],
            },
        },
        isLoading: false,
    },
    EMPTY_LIST_RESULT: {data: []},
    EMPTY_RESULT: {data: undefined, isLoading: false},
    mutable: {
        clusterElementContextValue: {} as Record<string, unknown>,
        clusterElementResult: undefined as unknown as Record<string, unknown>,
        componentDefinitionResult: {data: undefined, isLoading: false} as Record<string, unknown>,
        connectionsResult: {
            data: [] as {connectionParameters?: {url: string}; id: number; name: string}[],
            isLoading: false,
        },
    },
}));

vi.mock('@/pages/platform/workflow-editor/components/properties/Properties', async () => {
    const {useController} = await import('react-hook-form');

    const TemperatureInput = ({control}: {control: Control}) => {
        const {field} = useController({control, name: 'parameters.temperature'});

        return <input aria-label="temperature" {...field} />;
    };

    const MockProperties = ({
        control,
        hideFromAi,
        properties,
        toolsMode,
    }: {
        control: Control;
        hideFromAi?: boolean;
        properties: {name: string}[];
        toolsMode?: boolean;
    }) => (
        <div>
            {toolsMode && !hideFromAi && <span>AI buttons</span>}

            {properties.map((property) => (
                <span key={property.name}>property:{property.name}</span>
            ))}

            <TemperatureInput control={control} />
        </div>
    );

    return {default: MockProperties};
});

vi.mock('@/pages/platform/workflow-editor/components/properties/ClusterElementContext', () => ({
    ClusterElementProvider: ({children, value}: {children: ReactNode; value: Record<string, unknown>}) => {
        mutable.clusterElementContextValue = value;

        return <>{children}</>;
    },
}));

vi.mock('@/pages/platform/workflow-editor/providers/workflowEditorProvider', () => ({
    WorkflowMockProvider: ({children}: {children: ReactNode}) => <>{children}</>,
}));

vi.mock('@/shared/components/connection/ConnectionDialog', () => ({
    default: ({
        initialPrefillValue,
        onClose,
        onConnectionCreate,
    }: {
        initialPrefillValue?: string;
        onClose: () => void;
        onConnectionCreate: (id: number) => void;
    }) => (
        <div>
            <span>connection-dialog</span>

            <span>{`prefill:${initialPrefillValue}`}</span>

            <button onClick={onClose} type="button">
                Dismiss connection dialog
            </button>

            <button onClick={() => onConnectionCreate(9)} type="button">
                Finish connection
            </button>
        </div>
    ),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useClusterElementDefinitionQuery: () => mutable.clusterElementResult,
}));

vi.mock('@/shared/mutations/automation/connections.mutations', () => ({
    useCreateConnectionMutation: vi.fn(),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => EMPTY_LIST_RESULT,
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    ConnectionKeys: {connectionTags: () => ['connectionTags'], connections: ['connections']},
    useGetConnectionTagsQuery: () => EMPTY_LIST_RESULT,
    useGetWorkspaceConnectionsQuery: () => mutable.connectionsResult,
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => mutable.componentDefinitionResult,
}));

vi.mock('@/shared/queries/platform/triggerDefinitions.queries', () => ({
    useGetTriggerDefinitionQuery: () => EMPTY_RESULT,
}));

vi.mock('@/shared/queries/platform/useFormDisplayConditions', () => ({
    default: () => ({displayConditions: undefined, isEvaluating: false}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector) => selector({currentEnvironmentId: 123})),
}));

const TARGET: ComponentConfigDialogTargetI = {
    clusterElementName: 'model',
    componentName: 'openAi',
    componentVersion: 1,
};

let queryClient = new QueryClient();

const wrapElement = (ui: ReactNode) => (
    <QueryClientProvider client={queryClient}>
        <TooltipProvider>{ui}</TooltipProvider>
    </QueryClientProvider>
);

const wrap = (ui: ReactNode) => render(wrapElement(ui));

describe('ComponentConfigDialog', () => {
    beforeEach(() => {
        queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});
        mutable.clusterElementResult = CLUSTER_ELEMENT_DEFINITION_RESULT;
        mutable.clusterElementContextValue = {};
        mutable.componentDefinitionResult = {data: undefined, isLoading: false};
        mutable.connectionsResult = {data: [], isLoading: false};
    });

    it('carries the target definition connectionRequired into the cluster element context', async () => {
        mutable.componentDefinitionResult = {data: {connection: {}, connectionRequired: true}, isLoading: false};

        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        expect(mutable.clusterElementContextValue.connectionRequired).toBe(true);
        expect(mutable.clusterElementContextValue.connectionId).toBeUndefined();
    });

    it('shows only the properties of a component that defines no connection', () => {
        mutable.componentDefinitionResult = {data: {name: 'mathHelper'}, isLoading: false};

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        expect(screen.queryByRole('tab')).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Create new connection'})).not.toBeInTheDocument();
        expect(screen.getByText('property:temperature')).toBeInTheDocument();
    });

    it('renders every property of the target by default', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        expect(screen.getByText('property:model')).toBeInTheDocument();
        expect(screen.getByText('property:temperature')).toBeInTheDocument();
    });

    it.each([
        [undefined, 1],
        [true, 0],
    ])('offers the AI buttons unless they are hidden, hideFromAi %s', async (hideFromAi, count) => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(
            <ComponentConfigDialog
                hideFromAi={hideFromAi}
                onClose={vi.fn()}
                onSubmit={vi.fn()}
                open
                target={TARGET}
                workspaceId={7}
            />
        );

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        expect(screen.queryAllByText('AI buttons')).toHaveLength(count);
    });

    it('withholds an excluded property from the Properties tab', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(
            <ComponentConfigDialog
                excludedPropertyNames={['model']}
                onClose={vi.fn()}
                onSubmit={vi.fn()}
                open
                target={TARGET}
                workspaceId={7}
            />
        );

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        expect(screen.queryByText('property:model')).not.toBeInTheDocument();
        expect(screen.getByText('property:temperature')).toBeInTheDocument();
    });

    it('leaves out a hidden property without a default value and keeps a hidden one with a default value', async () => {
        mutable.clusterElementResult = {
            data: {
                clusterElementDefinition: {
                    properties: [
                        {name: 'channel', type: 'STRING'},
                        {hidden: true, name: 'respondentSearch', type: 'STRING'},
                        {defaultValue: 'v2', hidden: true, name: 'apiVersion', type: 'STRING'},
                    ],
                },
            },
            isLoading: false,
        };

        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        expect(screen.getByText('property:channel')).toBeInTheDocument();
        expect(screen.getByText('property:apiVersion')).toBeInTheDocument();
        expect(screen.queryByText('property:respondentSearch')).not.toBeInTheDocument();
    });

    it('keeps an excluded property out of the submitted parameters, seeded or inherited', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});
        const onSubmit = vi.fn();

        wrap(
            <ComponentConfigDialog
                excludedPropertyNames={['model']}
                initialValues={{connectionId: null, parameters: {model: 'gpt-4o', temperature: 0.2}}}
                onClose={vi.fn()}
                onSubmit={onSubmit}
                open
                target={TARGET}
                workspaceId={7}
            />
        );

        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(onSubmit).toHaveBeenCalledWith({connectionId: null, parameters: {temperature: 0.2}});
    });

    it('keeps edited parameters and pre-selects the only connection once a connection appears', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});
        const onSubmit = vi.fn();

        const dialog = (
            <ComponentConfigDialog onClose={vi.fn()} onSubmit={onSubmit} open target={TARGET} workspaceId={7} />
        );

        const {rerender} = wrap(dialog);

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        const temperatureInput = screen.getByLabelText('temperature');

        await user.clear(temperatureInput);
        await user.type(temperatureInput, '0.9');

        mutable.connectionsResult = {data: [{id: 5, name: 'Mine'}], isLoading: false};

        rerender(
            <QueryClientProvider client={new QueryClient()}>
                <TooltipProvider>{dialog}</TooltipProvider>
            </QueryClientProvider>
        );

        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(onSubmit).toHaveBeenCalledWith({
            connectionId: '5',
            parameters: {model: 'gpt-3.5-turbo-0125', temperature: '0.9'},
        });
    });

    it('keeps the edited values and the picked connection when the initial values arrive late', async () => {
        mutable.connectionsResult = {
            data: [
                {id: 5, name: 'Personal'},
                {id: 6, name: 'Work'},
            ],
            isLoading: false,
        };

        const user = userEvent.setup({pointerEventsCheck: 0});
        const onSubmit = vi.fn();

        const getDialog = (parameters: Record<string, unknown>) => (
            <QueryClientProvider client={new QueryClient()}>
                <TooltipProvider>
                    <ComponentConfigDialog
                        initialValues={{parameters}}
                        onClose={vi.fn()}
                        onSubmit={onSubmit}
                        open
                        target={TARGET}
                        workspaceId={7}
                    />
                </TooltipProvider>
            </QueryClientProvider>
        );

        const {rerender} = render(getDialog({}));

        await user.click(screen.getByRole('combobox'));
        await user.click(await screen.findByRole('option', {name: 'Work'}));

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        const temperatureInput = screen.getByLabelText('temperature');

        await user.clear(temperatureInput);
        await user.type(temperatureInput, '0.9');

        rerender(getDialog({prompt: "=fromAi('prompt')", temperature: "=fromAi('temperature')"}));

        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(onSubmit).toHaveBeenCalledWith({
            connectionId: '6',
            parameters: {model: 'gpt-3.5-turbo-0125', prompt: "=fromAi('prompt')", temperature: '0.9'},
        });
    });

    it('closes when the dialog is dismissed with Escape', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});
        const onClose = vi.fn();

        wrap(<ComponentConfigDialog onClose={onClose} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        await user.keyboard('{Escape}');

        expect(onClose).toHaveBeenCalledTimes(1);
    });

    it('requires a pick among several connections and submits the chosen one', async () => {
        mutable.connectionsResult = {
            data: [
                {id: 5, name: 'Personal'},
                {id: 6, name: 'Work'},
            ],
            isLoading: false,
        };

        const user = userEvent.setup({pointerEventsCheck: 0});
        const onSubmit = vi.fn();

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={onSubmit} open target={TARGET} workspaceId={7} />);

        expect(screen.getByText('Pick the openAi connection to use.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        await user.click(screen.getByRole('combobox'));
        await user.click(await screen.findByRole('option', {name: 'Work'}));

        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(onSubmit).toHaveBeenCalledWith({
                connectionId: '6',
                parameters: {model: 'gpt-3.5-turbo-0125', temperature: 0.7},
            });
        });
    });

    it('binds a newly created connection and hides the connection dialog', async () => {
        mutable.componentDefinitionResult = {
            data: {connection: {}, connectionRequired: true, name: 'openAi', title: 'OpenAI'},
            isLoading: false,
        };

        const user = userEvent.setup({pointerEventsCheck: 0});
        const onSubmit = vi.fn();

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={onSubmit} open target={TARGET} workspaceId={7} />);

        expect(screen.getByText('No OpenAI connections yet. Create one to use it here.')).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Create new connection'}));

        await user.click(screen.getByRole('button', {name: 'Finish connection'}));

        expect(screen.queryByText('connection-dialog')).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({connectionId: '9'}));
        });
    });

    it('hides the connection dialog without binding anything when it is dismissed', async () => {
        mutable.componentDefinitionResult = {data: {connection: {}, name: 'openAi'}, isLoading: false};

        const user = userEvent.setup({pointerEventsCheck: 0});
        const onSubmit = vi.fn();

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={onSubmit} open target={TARGET} workspaceId={7} />);

        await user.click(screen.getByRole('button', {name: 'Create new connection'}));

        expect(screen.getByText('connection-dialog')).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Dismiss connection dialog'}));

        expect(screen.queryByText('connection-dialog')).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({connectionId: null}));
        });
    });

    it('keeps the initial connection and turns blank values into null, nested ones included', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});
        const onSubmit = vi.fn();

        wrap(
            <ComponentConfigDialog
                initialValues={{connectionId: '3', parameters: {headers: {accept: '', host: 'api'}, model: ''}}}
                onClose={vi.fn()}
                onSubmit={onSubmit}
                open
                target={TARGET}
                workspaceId={7}
            />
        );

        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(onSubmit).toHaveBeenCalledWith({
                connectionId: '3',
                parameters: {headers: {accept: null, host: 'api'}, model: null, temperature: 0.7},
            });
        });
    });

    it('keeps Save disabled while the definition loads and enables it once it has loaded', () => {
        mutable.clusterElementResult = {data: undefined, isLoading: true};

        const {rerender} = wrap(
            <ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />
        );

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        mutable.clusterElementResult = CLUSTER_ELEMENT_DEFINITION_RESULT;

        rerender(
            wrapElement(
                <ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />
            )
        );

        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('keeps Save disabled while the connections load', () => {
        mutable.componentDefinitionResult = {data: {connection: {}}, isLoading: false};
        mutable.connectionsResult = {data: [], isLoading: true};

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    it('does not wait for connections of a component that defines none', () => {
        mutable.componentDefinitionResult = {data: {name: 'mathHelper'}, isLoading: false};
        mutable.connectionsResult = {data: [], isLoading: true};

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('enables Save again after the definition query failed', () => {
        mutable.clusterElementResult = {data: undefined, isLoading: false};

        wrap(<ComponentConfigDialog onClose={vi.fn()} onSubmit={vi.fn()} open target={TARGET} workspaceId={7} />);

        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('asks for a selection and submits nothing while the picker has no target', () => {
        const onSubmit = vi.fn();

        wrap(
            <ComponentConfigDialog
                onClose={vi.fn()}
                onSubmit={onSubmit}
                open
                picker={<span>picker</span>}
                target={null}
                workspaceId={7}
            />
        );

        expect(screen.getByText('Make a selection above to set its connection and properties.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        fireEvent.submit(screen.getByRole('button', {name: 'Save'}).closest('form')!);

        expect(onSubmit).not.toHaveBeenCalled();
    });

    describe('connections of a chosen server', () => {
        const NOTION_URL = 'https://mcp.notion.com/mcp';
        const LINEAR_URL = 'https://mcp.linear.app/mcp';

        const LINEAR_CONNECTION = {connectionParameters: {url: LINEAR_URL}, id: 3, name: 'Team Linear'};
        const NOTION_CONNECTION = {connectionParameters: {url: NOTION_URL}, id: 4, name: 'Team Notion'};
        const SECOND_NOTION_CONNECTION = {connectionParameters: {url: NOTION_URL}, id: 5, name: 'My Notion'};

        const acceptUrl =
            (url: string): ComponentConfigDialogPropsType['connectionFilter'] =>
            (connection) =>
                connection.connectionParameters?.url === url;

        const acceptLinear = acceptUrl(LINEAR_URL);
        const acceptNotion = acceptUrl(NOTION_URL);
        const acceptNothing = acceptUrl('https://nothing.example.com');

        const onSubmit = vi.fn();

        const getDialog = (props: Partial<ComponentConfigDialogPropsType>) => (
            <QueryClientProvider client={new QueryClient()}>
                <TooltipProvider>
                    <ComponentConfigDialog
                        onClose={vi.fn()}
                        onSubmit={onSubmit}
                        open
                        target={TARGET}
                        workspaceId={7}
                        {...props}
                    />
                </TooltipProvider>
            </QueryClientProvider>
        );

        const save = async (user: ReturnType<typeof userEvent.setup>) =>
            user.click(screen.getByRole('button', {name: 'Save'}));

        const expectSubmittedConnection = async (connectionId: string) =>
            waitFor(() => {
                expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({connectionId}));
            });

        beforeEach(() => {
            onSubmit.mockReset();

            mutable.componentDefinitionResult = {data: {connection: {}, name: 'mcpClient'}, isLoading: false};
        });

        it('does not select or submit the only connection when the filter rejects it', () => {
            mutable.connectionsResult = {data: [LINEAR_CONNECTION], isLoading: false};

            render(getDialog({connectionFilter: acceptNotion, connectionRequired: true}));

            expect(screen.getByRole('combobox')).toHaveTextContent('No connections available');
            expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
        });

        it('pre-selects the only connection the filter accepts', async () => {
            mutable.connectionsResult = {data: [LINEAR_CONNECTION, NOTION_CONNECTION], isLoading: false};

            const user = userEvent.setup({pointerEventsCheck: 0});

            render(getDialog({connectionFilter: acceptNotion, connectionRequired: true}));

            await save(user);

            await expectSubmittedConnection('4');
        });

        it('drops the picked connection when the selection key changes', async () => {
            mutable.connectionsResult = {
                data: [LINEAR_CONNECTION, NOTION_CONNECTION, SECOND_NOTION_CONNECTION],
                isLoading: false,
            };

            const user = userEvent.setup({pointerEventsCheck: 0});

            const {rerender} = render(
                getDialog({connectionFilter: acceptNotion, connectionRequired: true, selectionKey: 'notion'})
            );

            await user.click(screen.getByRole('combobox'));
            await user.click(await screen.findByRole('option', {name: 'My Notion'}));

            rerender(getDialog({connectionFilter: acceptLinear, connectionRequired: true, selectionKey: 'linear'}));

            await save(user);

            await expectSubmittedConnection('3');
        });

        it('selects nothing after the selection key changes when no connection fits', async () => {
            mutable.connectionsResult = {data: [NOTION_CONNECTION], isLoading: false};

            const {rerender} = render(
                getDialog({connectionFilter: acceptNotion, connectionRequired: true, selectionKey: 'notion'})
            );

            expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();

            rerender(getDialog({connectionFilter: acceptNothing, connectionRequired: true, selectionKey: 'other'}));

            await waitFor(() => {
                expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
            });
        });

        it('keeps a connection created here although the filter rejects it, until the selection key changes', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            const notionProps = {connectionFilter: acceptNotion, connectionRequired: true, selectionKey: 'notion'};

            const {rerender} = render(getDialog(notionProps));

            await user.click(screen.getByRole('button', {name: 'Create new connection'}));
            await user.click(screen.getByRole('button', {name: 'Finish connection'}));

            mutable.connectionsResult = {
                data: [{connectionParameters: {url: 'https://proxy.example.com'}, id: 9, name: 'Proxied Notion'}],
                isLoading: false,
            };

            rerender(getDialog(notionProps));

            expect(screen.getByRole('combobox')).toHaveTextContent('Proxied Notion');

            await save(user);

            await expectSubmittedConnection('9');

            rerender(getDialog({connectionFilter: acceptLinear, connectionRequired: true, selectionKey: 'linear'}));

            await waitFor(() => {
                expect(screen.getByRole('combobox')).toHaveTextContent('No connections available');
            });

            expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
        });

        it('requires a connection only when asked to', () => {
            const {rerender} = render(getDialog({connectionRequired: true}));

            expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

            rerender(getDialog({}));

            expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
        });

        it('passes the prefill value to the connection dialog', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            render(getDialog({connectionPrefillValue: 'notion'}));

            await user.click(screen.getByRole('button', {name: 'Create new connection'}));

            expect(screen.getByText('prefill:notion')).toBeInTheDocument();
        });
    });
});

describe('ComponentConfigDialog renderProperties', () => {
    const renderProperties: NonNullable<ComponentConfigDialogPropsType['renderProperties']> = ({
        connectionId,
        onChange,
        parameters,
    }) => (
        <div>
            <span>{`connection:${connectionId}`}</span>

            <span>{JSON.stringify(parameters)}</span>

            <button onClick={() => onChange({toolPermissions: {'a.b': 'block'}})} type="button">
                Change
            </button>
        </div>
    );

    const renderDialog = (parameters: Record<string, unknown>) => {
        const onSubmit = vi.fn();

        mutable.connectionsResult = {data: [{id: 4, name: 'Notion'}], isLoading: false};

        render(
            <QueryClientProvider client={new QueryClient()}>
                <TooltipProvider>
                    <ComponentConfigDialog
                        initialValues={{parameters}}
                        onClose={vi.fn()}
                        onSubmit={onSubmit}
                        open
                        renderProperties={renderProperties}
                        target={TARGET}
                        workspaceId={1}
                    />
                </TooltipProvider>
            </QueryClientProvider>
        );

        return {onSubmit, user: userEvent.setup({pointerEventsCheck: 0})};
    };

    it('replaces the generated fields and seeds none of their defaults', async () => {
        const {onSubmit, user} = renderDialog({toolFilterType: 'include'});

        await user.click(screen.getByRole('tab', {name: 'Properties'}));

        expect(screen.getByText('connection:4')).toBeInTheDocument();
        expect(screen.getByText('{"toolFilterType":"include"}')).toBeInTheDocument();
        expect(screen.queryByText('property:model')).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(onSubmit).toHaveBeenCalledWith({connectionId: '4', parameters: {toolFilterType: 'include'}});
        });
    });

    it('submits the changed parameters without the removed ones', async () => {
        const {onSubmit, user} = renderDialog({toolFilterType: 'include'});

        await user.click(screen.getByRole('tab', {name: 'Properties'}));
        await user.click(screen.getByRole('button', {name: 'Change'}));
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(onSubmit).toHaveBeenCalledWith({
                connectionId: '4',
                parameters: {toolPermissions: {'a.b': 'block'}},
            });
        });
    });
});

vi.mock('@/pages/platform/workflow-editor/utils/saveProperty', () => ({default: vi.fn()}));
vi.mock('@/pages/platform/workflow-editor/utils/deleteProperty', () => ({default: vi.fn()}));
vi.mock('@/shared/queries/platform/workflowNodeOptions.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/platform/workflowNodeOptions.queries')>()),
    useGetClusterElementNodeOptionsQuery: vi.fn(),
}));

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import Property from '@/pages/platform/workflow-editor/components/properties/Property';
import {workflowEditorProviderTestValue} from '@/pages/platform/workflow-editor/providers/tests/workflowEditorProviderTestValue';
import {WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import deleteProperty from '@/pages/platform/workflow-editor/utils/deleteProperty';
import saveProperty from '@/pages/platform/workflow-editor/utils/saveProperty';
import {WorkflowNodeOptionApi} from '@/shared/middleware/platform/configuration';
import {useGetClusterElementNodeOptionsQuery} from '@/shared/queries/platform/workflowNodeOptions.queries';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {PropertyAllType} from '@/shared/types';
import {render} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {type Mock, afterEach, beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

const ANYONE_TEXT = 'Anyone who gets the request can answer.';
const SAVED_LIST_TEXT = 'The saved list stays in use until you enter an expression.';
const SAVE_FAILED_TEXT = 'The last change could not be saved.';

const respondentsProperty = {
    controlType: 'ARRAY_BUILDER',
    expressionEnabled: true,
    items: [
        {
            controlType: 'OBJECT_BUILDER',
            properties: [
                {
                    controlType: 'SELECT',
                    label: 'Place',
                    name: 'place',
                    options: [
                        {label: 'Slack', value: 'SLACK'},
                        {label: 'Telegram', value: 'TELEGRAM'},
                        {label: 'Discord', value: 'DISCORD'},
                        {label: 'WhatsApp', value: 'WHATSAPP'},
                        {label: 'Microsoft Teams Bot', value: 'MICROSOFT_TEAMS_BOT'},
                        {label: 'ByteChef', value: 'BYTECHEF'},
                    ],
                    required: true,
                    type: 'STRING',
                },
                {controlType: 'TEXT', label: 'ID', name: 'id', required: true, type: 'STRING'},
                {controlType: 'TEXT', label: 'Name', name: 'name', type: 'STRING'},
            ],
            type: 'OBJECT',
        },
    ],
    label: 'Who Can Answer',
    name: 'respondents',
    type: 'ARRAY',
} as unknown as PropertyAllType;

const unrelatedProperty = {
    controlType: 'ARRAY_BUILDER',
    expressionEnabled: true,
    items: [
        {
            controlType: 'OBJECT_BUILDER',
            properties: [
                {controlType: 'TEXT', label: 'ID', name: 'id', type: 'STRING'},
                {controlType: 'TEXT', label: 'Name', name: 'name', type: 'STRING'},
                {controlType: 'TEXT', label: 'Place', name: 'place', type: 'STRING'},
            ],
            type: 'OBJECT',
        },
    ],
    label: 'Respondents',
    name: 'respondents',
    type: 'ARRAY',
} as unknown as PropertyAllType;

const slackChannel = {name: 'slack_1', parameters: {channel: 'C1'}, type: 'slack/v1/slack'};
const telegramChannel = {name: 'telegram_1', type: 'telegram/v1/telegram'};
const discordChannel = {name: 'discord_1', type: 'discord/v1/discord'};
const whatsAppChannel = {name: 'whatsApp_1', type: 'whatsApp/v1/whatsApp'};
const teamsBotChannel = {name: 'microsoftTeamsBot_1', type: 'microsoftTeamsBot/v1/microsoftTeamsBot'};
const allChannels = [slackChannel, telegramChannel, discordChannel, whatsAppChannel, teamsBotChannel];
const allPlaces = ['Slack', 'Telegram', 'Discord', 'WhatsApp', 'Microsoft Teams Bot', 'ByteChef'];

const queryMock = useGetClusterElementNodeOptionsQuery as unknown as Mock;
const deleteMock = deleteProperty as unknown as Mock;
const saveMock = saveProperty as unknown as Mock;

const getParameters = () =>
    useWorkflowNodeDetailsPanelStore.getState().currentNode?.parameters as Record<string, unknown>;

const replaceParameters = (parameters: Record<string, unknown>) =>
    useWorkflowNodeDetailsPanelStore.setState((state) => ({
        currentNode: {...state.currentNode!, parameters: structuredClone(parameters)} as typeof state.currentNode,
    }));

const setStep = ({
    channels = [],
    parameters = {},
}: {channels?: Array<unknown>; parameters?: Record<string, unknown>} = {}) => {
    useWorkflowEditorStore.setState({rootClusterElementNodeData: undefined});

    useWorkflowDataStore.setState({
        workflow: {
            definition: JSON.stringify({
                tasks: [
                    {
                        clusterElements: {approvalChannels: channels},
                        name: 'approval_1',
                        parameters,
                        type: 'approval/v1/requestApproval',
                    },
                ],
            }),
            id: 'wf-respondents',
            nodeNames: [],
            tasks: [{name: 'approval_1', parameters, type: 'approval/v1/requestApproval'}],
        },
    } as unknown as Partial<ReturnType<typeof useWorkflowDataStore.getState>>);

    useWorkflowNodeDetailsPanelStore.setState({
        currentNode: {
            componentName: 'approval',
            displayConditions: {},
            metadata: {},
            name: 'approval_1',
            parameters,
            workflowNodeName: 'approval_1',
        },
        pillTarget: null,
    } as unknown as Partial<ReturnType<typeof useWorkflowNodeDetailsPanelStore.getState>>);
};

const setChannels = (channels: Array<unknown>) =>
    act(() =>
        useWorkflowDataStore.setState((state) => ({
            workflow: {
                ...state.workflow,
                definition: JSON.stringify({
                    tasks: [
                        {
                            clusterElements: {approvalChannels: channels},
                            name: 'approval_1',
                            type: 'approval/v1/requestApproval',
                        },
                    ],
                }),
            },
        }))
    );

const renderProperty = (property: PropertyAllType = respondentsProperty) =>
    render(
        <TooltipProvider>
            <WorkflowEditorProvider value={workflowEditorProviderTestValue as never}>
                <Property path="respondents" property={property} />
            </WorkflowEditorProvider>
        </TooltipProvider>
    );

const addPerson = async (user: ReturnType<typeof userEvent.setup>, place: string) => {
    await user.click(screen.getByRole('button', {name: 'Add person'}));

    const row = screen.getAllByRole('group', {name: /^Person \d+$/}).at(-1)!;

    await user.click(within(row).getByRole('combobox', {name: 'Place'}));
    await user.click(await screen.findByRole('option', {name: place}));

    return row;
};

const getOfferedPlaces = async (user: ReturnType<typeof userEvent.setup>, position: number) => {
    await user.click(within(getRow(position)).getByRole('combobox', {name: 'Place'}));

    const places = (await screen.findAllByRole('option')).map((option) => option.textContent);

    await user.keyboard('{Escape}');

    return places;
};

const getRow = (position: number) => screen.getByRole('group', {name: `Person ${position}`});

const getLastQuery = () => queryMock.mock.calls.filter(([, enabled]) => enabled).at(-1)?.[0];

const insertIntoEditor = async (content: string | object) => {
    const editor = await screen.findByRole('textbox');

    const tiptapEditor = (
        editor as unknown as {editor: {commands: {insertContent: (content: string | object) => void}}}
    ).editor;

    act(() => tiptapEditor.commands.insertContent(content));
};

const setAgentStep = (toolName: string, parameters: Record<string, unknown> = {}) => {
    setStep();

    useWorkflowDataStore.setState({
        workflow: {
            definition: JSON.stringify({
                tasks: [
                    {
                        clusterElements: {
                            tools: [
                                {
                                    clusterElements: {approvalChannels: [{...slackChannel, name: 'slack_other'}]},
                                    name: 'approvalGate_1',
                                    type: 'aiAgentUtils/v1/approvalToolGate',
                                },
                                {
                                    clusterElements: {approvalChannels: [{...slackChannel, name: 'slack_2'}]},
                                    name: 'askUserQuestion_1',
                                    type: 'aiAgentUtils/v1/askUserQuestion',
                                },
                                {name: 'askUserQuestion_2', type: 'aiAgentUtils/v1/askUserQuestion'},
                                {
                                    clusterElements: {approvalChannels: [discordChannel]},
                                    name: 'requestApproval_1',
                                    type: 'approval/v1/requestApproval',
                                },
                            ],
                        },
                        name: 'aiAgent_1',
                        type: 'aiAgent/v1/chat',
                    },
                ],
            }),
            id: 'wf-agent',
            nodeNames: [],
        },
    } as unknown as Partial<ReturnType<typeof useWorkflowDataStore.getState>>);

    useWorkflowEditorStore.setState({
        rootClusterElementNodeData: {
            componentName: 'aiAgent',
            name: 'aiAgent_1',
            workflowNodeName: 'aiAgent_1',
        },
    } as unknown as Partial<ReturnType<typeof useWorkflowEditorStore.getState>>);

    useWorkflowNodeDetailsPanelStore.setState({
        currentNode: {
            clusterElementType: 'tools',
            componentName: 'aiAgentUtils',
            metadata: {},
            name: toolName,
            parameters,
            workflowNodeName: toolName,
        },
    } as unknown as Partial<ReturnType<typeof useWorkflowNodeDetailsPanelStore.getState>>);
};

const flushSaves = async (count: number) => {
    await waitFor(() => expect(saveMock).toHaveBeenCalledTimes(count), {interval: 5, timeout: 5000});
};

describe('RespondentsField', () => {
    let user: ReturnType<typeof userEvent.setup>;

    beforeAll(() => {
        Element.prototype.hasPointerCapture = vi.fn(() => false);
        Element.prototype.setPointerCapture = vi.fn();
        Element.prototype.releasePointerCapture = vi.fn();
    });

    beforeEach(() => {
        user = userEvent.setup({pointerEventsCheck: 0});

        environmentStore.setState({currentEnvironmentId: 2});

        queryMock.mockReset();
        queryMock.mockReturnValue({data: undefined, isError: false, isFetching: false});

        deleteMock.mockReset();
        deleteMock.mockImplementation((_workflowId: string, path: string) => {
            const parameters = {...getParameters()};

            delete parameters[path];

            replaceParameters(parameters);
        });

        saveMock.mockReset();
        saveMock.mockImplementation(({path, value}: {path: string; value: unknown}) =>
            replaceParameters({...getParameters(), [path]: value})
        );
    });

    it('says that anyone can answer when no list is set', () => {
        setStep();

        renderProperty();

        expect(screen.getByText(ANYONE_TEXT)).toBeInTheDocument();
        expect(saveMock).not.toHaveBeenCalled();
        expect(deleteMock).not.toHaveBeenCalled();
    });

    it('adds a ByteChef person by email', async () => {
        setStep();

        renderProperty();

        const row = await addPerson(user, 'ByteChef');

        expect(within(row).getByText('Use the email of an existing ByteChef account.')).toBeInTheDocument();

        await user.type(within(row).getByLabelText('ID'), 'ana@example.com');
        await user.type(within(row).getByLabelText('Name'), 'Ana');
        await user.tab();

        await waitFor(() =>
            expect(getParameters()).toEqual({respondents: [{id: 'ana@example.com', name: 'Ana', place: 'BYTECHEF'}]})
        );

        expect(saveMock.mock.lastCall?.[0]).toMatchObject({path: 'respondents', type: 'ARRAY'});
        expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();
    });

    it("searches Slack users through the step's Slack channel", async () => {
        setStep({channels: [telegramChannel, slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'an');

        await waitFor(() => expect(getLastQuery()).toBeDefined());

        expect(getLastQuery().request).toEqual({
            clusterElementType: 'approvalChannels',
            clusterElementWorkflowNodeName: 'slack_1',
            environmentId: 2,
            id: 'wf-respondents',
            propertyName: 'respondentSearch',
            workflowNodeName: 'approval_1',
        });
    });

    describe('loading the Slack people', () => {
        const users = [
            {label: 'Ana Horvat (@ana)', value: 'U1'},
            {label: 'Boris Novak (@boris)', value: 'U2'},
        ];

        let loadUsers: Mock;

        beforeEach(async () => {
            const {useGetClusterElementNodeOptionsQuery: useActualQuery} = await vi.importActual<
                typeof import('@/shared/queries/platform/workflowNodeOptions.queries')
            >('@/shared/queries/platform/workflowNodeOptions.queries');

            queryMock.mockImplementation(useActualQuery);

            loadUsers = vi.spyOn(WorkflowNodeOptionApi.prototype, 'getClusterElementNodeOptions') as unknown as Mock;

            loadUsers.mockReset();
            loadUsers.mockResolvedValue(users);
        });

        afterEach(() => loadUsers.mockRestore());

        it('loads once for every search and row, and only from two typed characters', async () => {
            setStep({channels: [slackChannel]});

            renderProperty();

            const firstRow = await addPerson(user, 'Slack');

            const firstInput = within(firstRow).getByLabelText('ID');

            await user.type(firstInput, 'a');

            expect(loadUsers).not.toHaveBeenCalled();

            await user.type(firstInput, 'n');

            expect(await within(firstRow).findByRole('button', {name: /^Ana Horvat/})).toBeInTheDocument();
            expect(loadUsers).toHaveBeenCalledTimes(1);
            expect(loadUsers.mock.calls[0][0]).not.toHaveProperty('searchText');

            await user.clear(firstInput);
            await user.type(firstInput, 'novak');

            expect(within(firstRow).getByRole('button', {name: /^Boris Novak/})).toBeInTheDocument();
            expect(within(firstRow).queryByRole('button', {name: /^Ana Horvat/})).not.toBeInTheDocument();

            await user.click(within(firstRow).getByRole('button', {name: /^Boris Novak/}));

            const secondRow = await addPerson(user, 'Slack');

            await user.type(within(secondRow).getByLabelText('ID'), 'ana');

            expect(within(secondRow).getByRole('button', {name: /^Ana Horvat/})).toBeInTheDocument();
            expect(loadUsers).toHaveBeenCalledTimes(1);
        });

        it('keeps the results visible on each keystroke', async () => {
            setStep({channels: [slackChannel]});

            renderProperty();

            const row = await addPerson(user, 'Slack');

            const input = within(row).getByLabelText('ID');

            await user.type(input, 'ho');

            expect(await within(row).findByRole('button', {name: /^Ana Horvat/})).toBeInTheDocument();

            fireEvent.change(input, {target: {value: 'hor'}});

            expect(within(row).getByRole('button', {name: /^Ana Horvat/})).toBeInTheDocument();
            expect(within(row).queryByText('Searching Slack...')).not.toBeInTheDocument();
        });

        it('does not try again by itself when loading fails', async () => {
            loadUsers.mockRejectedValue(new Error('missing_scope'));

            setStep({channels: [slackChannel]});

            const queryClient = new QueryClient({defaultOptions: {queries: {retry: 3, retryDelay: 0}}});

            render(
                <QueryClientProvider client={queryClient}>
                    <TooltipProvider>
                        <WorkflowEditorProvider value={workflowEditorProviderTestValue as never}>
                            <Property path="respondents" property={respondentsProperty} />
                        </WorkflowEditorProvider>
                    </TooltipProvider>
                </QueryClientProvider>
            );

            const row = await addPerson(user, 'Slack');

            await user.type(within(row).getByLabelText('ID'), 'an');

            expect(
                await within(row).findByText('Slack people could not be loaded. Enter the user ID instead.')
            ).toBeInTheDocument();
            expect(loadUsers).toHaveBeenCalledTimes(1);
        });
    });

    it.each(['blur', 'Escape'])('offers the confirm button again on focus after %s', async (leaving) => {
        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        const input = within(row).getByLabelText('ID');

        await user.type(input, 'ana');

        expect(within(row).getByRole('button', {name: 'Use "ana" as the ID'})).toBeInTheDocument();

        if (leaving === 'Escape') {
            await user.keyboard('{Escape}');
        }

        await user.click(within(row).getByLabelText('Name'));

        expect(within(row).queryByRole('button', {name: 'Use "ana" as the ID'})).not.toBeInTheDocument();

        await user.click(input);
        await user.click(within(row).getByRole('button', {name: 'Use "ana" as the ID'}));

        await flushSaves(1);

        expect(getParameters()).toEqual({respondents: [{id: 'ana', place: 'SLACK'}]});
    });

    it('does not open the search when a finished ID gets the focus', async () => {
        setStep({channels: [slackChannel], parameters: {respondents: [{id: 'U1', place: 'SLACK'}]}});

        renderProperty();

        await user.click(within(getRow(1)).getByLabelText('ID'));

        expect(within(getRow(1)).queryByText('No Slack person matches.')).not.toBeInTheDocument();
        expect(getLastQuery()).toBeUndefined();
    });

    it('takes an unconfirmed ID as typed text once no Slack channel is left', async () => {
        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'ana');
        await user.tab();

        expect(within(row).getByText('Not saved yet. Pick a person, or enter a Slack user ID.')).toBeInTheDocument();
        expect(saveMock).not.toHaveBeenCalled();

        act(() =>
            useWorkflowDataStore.setState((state) => ({
                workflow: {
                    ...state.workflow,
                    definition: JSON.stringify({tasks: [{name: 'approval_1', type: 'approval/v1/requestApproval'}]}),
                },
            }))
        );

        await flushSaves(1);

        expect(getParameters()).toEqual({respondents: [{id: 'ana', place: 'SLACK'}]});
        expect(within(getRow(1)).queryByText(/^Not saved/)).not.toBeInTheDocument();
    });

    it('keeps a saved ID when no Slack channel is left while a search is unconfirmed', async () => {
        setStep({channels: [slackChannel], parameters: {respondents: [{id: 'U1', place: 'SLACK'}]}});

        renderProperty();

        await user.clear(within(getRow(1)).getByLabelText('ID'));
        await user.type(within(getRow(1)).getByLabelText('ID'), 'ana');
        await user.tab();

        expect(saveMock).not.toHaveBeenCalled();

        act(() =>
            useWorkflowDataStore.setState((state) => ({
                workflow: {
                    ...state.workflow,
                    definition: JSON.stringify({
                        tasks: [
                            {
                                name: 'approval_1',
                                parameters: {respondents: [{id: 'U1', place: 'SLACK'}]},
                                type: 'approval/v1/requestApproval',
                            },
                        ],
                    }),
                },
            }))
        );

        const row = await addPerson(user, 'ByteChef');

        await user.type(within(row).getByLabelText('ID'), 'eva@example.com');
        await user.tab();

        await flushSaves(1);

        expect(saveMock.mock.calls[0][0].value).toEqual([
            {id: 'U1', place: 'SLACK'},
            {id: 'eva@example.com', place: 'BYTECHEF'},
        ]);
    });

    it('describes the ID by its problem and by the search results', async () => {
        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        const input = within(row).getByLabelText('ID');

        await user.type(input, 'ana');

        expect(input).toBeInvalid();
        expect(input).toHaveAccessibleDescription(
            'Not saved yet. Pick a person, or enter a Slack user ID. No Slack person matches.'
        );
    });

    it('picking a Slack user fills ID and Name', async () => {
        queryMock.mockReturnValue({
            data: [
                {label: 'Boris', value: 'U2'},
                {label: 'Ana', value: 'U1'},
            ],
            isError: false,
            isFetching: false,
        });

        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'an');

        const option = await within(row).findByRole('button', {name: /^Ana/});

        expect(within(row).queryByRole('button', {name: /^Boris/})).not.toBeInTheDocument();

        await user.click(option);

        expect(within(row).getByLabelText('ID')).toHaveValue('U1');
        expect(within(row).getByLabelText('Name')).toHaveValue('Ana');

        await flushSaves(1);

        expect(getParameters()).toEqual({respondents: [{id: 'U1', name: 'Ana', place: 'SLACK'}]});
    });

    it('does not save search text as an ID unless it is confirmed', async () => {
        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'ana');

        expect(within(row).getByText('Not saved yet. Pick a person, or enter a Slack user ID.')).toBeInTheDocument();

        await user.click(await within(row).findByRole('button', {name: 'Use "ana" as the ID'}));

        await flushSaves(1);

        expect(getParameters()).toEqual({respondents: [{id: 'ana', place: 'SLACK'}]});
    });

    it('takes a Slack user ID typed by hand while the search is available', async () => {
        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'U012AB3CD');
        await user.tab();

        await flushSaves(1);

        expect(getParameters()).toEqual({respondents: [{id: 'U012AB3CD', place: 'SLACK'}]});
    });

    it('shows that the Slack search is loading and that it failed', async () => {
        queryMock.mockReturnValue({data: undefined, isError: false, isFetching: true});

        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'an');

        expect(await within(row).findByText('Searching Slack...')).toBeInTheDocument();

        queryMock.mockReturnValue({data: undefined, isError: true, isFetching: false});

        await user.type(within(row).getByLabelText('ID'), 'a');

        expect(
            await within(row).findByText('Slack people could not be loaded. Enter the user ID instead.')
        ).toBeInTheDocument();
    });

    it('without a Slack channel the ID is typed in', async () => {
        setStep({channels: [telegramChannel], parameters: {respondents: [{id: 'U1', place: 'SLACK'}]}});

        renderProperty();

        await user.type(within(getRow(1)).getByLabelText('ID'), '2');
        await user.tab();

        await flushSaves(1);

        expect(getParameters()).toEqual({respondents: [{id: 'U12', place: 'SLACK'}]});
        expect(queryMock.mock.calls.every(([, enabled]) => !enabled)).toBe(true);
    });

    it.each([
        ['approvalGate_1', 'slack_other'],
        ['askUserQuestion_1', 'slack_2'],
    ])('searches through the channel nested under the %s tool of an agent', async (toolName, channelName) => {
        setAgentStep(toolName);

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'an');

        await waitFor(() => expect(getLastQuery()).toBeDefined());

        expect(getLastQuery().request).toMatchObject({
            clusterElementType: 'approvalChannels',
            clusterElementWorkflowNodeName: channelName,
            workflowNodeName: 'aiAgent_1',
        });
    });

    it('searches through the first of two Slack channels', async () => {
        setStep({channels: [slackChannel, {...slackChannel, name: 'slack_2'}]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), 'an');

        await waitFor(() => expect(getLastQuery()).toBeDefined());

        expect(getLastQuery().request).toMatchObject({clusterElementWorkflowNodeName: 'slack_1'});
    });

    it('clearing an expression removes the parameter, never saves null', async () => {
        setStep({parameters: {respondents: '${trigger_1.people}'}});

        renderProperty();

        await waitFor(() => expect(screen.getByRole('switch', {name: 'Text'})).toBeChecked());

        await user.click(screen.getByRole('switch', {name: 'Text'}));

        await waitFor(() => expect(deleteMock).toHaveBeenCalled());

        expect(deleteMock.mock.lastCall?.[1]).toBe('respondents');
        expect(saveMock).not.toHaveBeenCalled();
        expect(getParameters()).toEqual({});
        expect(await screen.findByText(ANYONE_TEXT)).toBeInTheDocument();
    });

    it('emptying the expression editor removes the parameter, never saves null', async () => {
        setStep({parameters: {respondents: "=people['ana']"}});

        renderProperty();

        const editor = await screen.findByRole('textbox');

        await waitFor(() => expect(editor).toHaveTextContent("people['ana']"));

        const tiptapEditor = (editor as unknown as {editor: {commands: {clearContent: (emit: boolean) => void}}})
            .editor;

        act(() => tiptapEditor.commands.clearContent(true));

        await waitFor(() => expect(deleteMock).toHaveBeenCalled(), {interval: 5, timeout: 5000});

        expect(saveMock).not.toHaveBeenCalled();
        expect(getParameters()).toEqual({});
    });

    it('switching an empty list to a formula saves nothing until something is entered', async () => {
        setStep();

        renderProperty();

        await user.click(screen.getByRole('switch', {name: 'Formula'}));

        expect(await screen.findByRole('textbox')).toBeInTheDocument();
        expect(screen.getByText(ANYONE_TEXT)).toBeInTheDocument();
        expect(saveMock).not.toHaveBeenCalled();
        expect(getParameters()).toEqual({});
    });

    describe.each([
        {content: {attrs: {id: 'trigger_1.people'}, type: 'mention'}, saved: '${trigger_1.people}', switchName: 'Text'},
        {content: "people['ana']", saved: "=people['ana']", switchName: 'Formula'},
    ])('replacing the list through the $switchName switch', ({content, saved, switchName}) => {
        const respondents = [{id: 'U1', name: 'Ana', place: 'SLACK'}];

        const replaceList = async () => {
            await user.click(screen.getByRole('switch', {name: switchName}));
            await user.click(await screen.findByRole('button', {name: 'Replace'}));

            return await screen.findByRole('textbox');
        };

        it('keeps the saved list until an expression is entered', async () => {
            setStep({parameters: {respondents}});

            renderProperty();

            await user.click(screen.getByRole('switch', {name: switchName}));

            expect(
                await screen.findByText(
                    'The saved list in Who Can Answer stays in use until you enter an expression, which then replaces it. People who are not saved yet are removed.'
                )
            ).toBeInTheDocument();

            await user.click(screen.getByRole('button', {name: 'Replace'}));

            const editor = await screen.findByRole('textbox');

            expect(screen.getByText(SAVED_LIST_TEXT)).toBeInTheDocument();
            expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();
            expect(editor).toHaveTextContent('');
            expect(screen.queryByText(/U1|Ana/)).not.toBeInTheDocument();
            expect(getParameters()).toEqual({respondents});
            expect(deleteMock).not.toHaveBeenCalled();
            expect(saveMock).not.toHaveBeenCalled();
        });

        it('overwrites the list with the expression in one save', async () => {
            setStep({parameters: {respondents}});

            renderProperty();

            await replaceList();
            await insertIntoEditor(content);

            await waitFor(() => expect(getParameters()).toEqual({respondents: saved}), {interval: 5, timeout: 5000});

            expect(saveMock).toHaveBeenCalledTimes(1);
            expect(deleteMock).not.toHaveBeenCalled();
            expect(screen.queryByText(SAVED_LIST_TEXT)).not.toBeInTheDocument();
            expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();
        });

        it('shows the list again after switching back', async () => {
            setStep({parameters: {respondents}});

            renderProperty();

            await replaceList();

            await user.click(screen.getByRole('switch', {name: switchName}));

            expect(within(await screen.findByRole('group', {name: 'Person 1'})).getByLabelText('ID')).toHaveValue('U1');
            expect(getParameters()).toEqual({respondents});
            expect(deleteMock).not.toHaveBeenCalled();
            expect(saveMock).not.toHaveBeenCalled();
        });

        it('keeps the list when the panel is left before anything is entered', async () => {
            setStep({parameters: {respondents}});

            const {unmount} = renderProperty();

            await replaceList();

            unmount();

            renderProperty();

            expect(within(getRow(1)).getByLabelText('ID')).toHaveValue('U1');
            expect(getParameters()).toEqual({respondents});
            expect(deleteMock).not.toHaveBeenCalled();
            expect(saveMock).not.toHaveBeenCalled();
        });
    });

    it('does not take text without a data pill for an expression', async () => {
        const respondents = [{id: 'U1', place: 'SLACK'}];

        setStep({parameters: {respondents}});

        const {unmount} = renderProperty();

        await user.click(screen.getByRole('switch', {name: 'Text'}));
        await user.click(await screen.findByRole('button', {name: 'Replace'}));
        await insertIntoEditor('ana');

        unmount();

        expect(getParameters()).toEqual({respondents});
        expect(saveMock).not.toHaveBeenCalled();
    });

    it('says that only unfinished people are lost when nothing is saved', async () => {
        setStep();

        renderProperty();

        await addPerson(user, 'ByteChef');

        await user.click(screen.getByRole('switch', {name: 'Formula'}));

        expect(
            await screen.findByText('People in Who Can Answer who are not saved yet are removed.')
        ).toBeInTheDocument();
    });

    it.each(['Text', 'Formula'])(
        'offers no button that lets AI fill the whole list after the %s switch',
        async (switchName) => {
            setAgentStep('approvalGate_1');

            const {container} = renderProperty();

            await user.click(screen.getByRole('switch', {name: switchName}));

            const editor = await screen.findByRole('textbox');

            expect(container.querySelector('.lucide-sparkles')).not.toBeInTheDocument();
            expect(editor.querySelector('[data-placeholder*="AI"]')).not.toBeInTheDocument();
        }
    );

    it('does not show a failed save as saved and sends the same list again', async () => {
        saveMock.mockImplementationOnce(({errorCallback}: {errorCallback?: () => void}) => errorCallback?.());

        setStep();

        renderProperty();

        const row = await addPerson(user, 'ByteChef');

        await user.type(within(row).getByLabelText('ID'), 'ana@example.com');
        await user.tab();

        await flushSaves(1);

        expect(screen.getByText(ANYONE_TEXT)).toBeInTheDocument();
        expect(screen.getByText(SAVE_FAILED_TEXT)).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Try again'}));

        await flushSaves(2);

        expect(saveMock.mock.calls[1][0].value).toEqual(saveMock.mock.calls[0][0].value);
        expect(getParameters()).toEqual({respondents: [{id: 'ana@example.com', place: 'BYTECHEF'}]});
        expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();
        expect(screen.queryByText(SAVE_FAILED_TEXT)).not.toBeInTheDocument();
    });

    it('stops saying that the last change failed once the list is changed from outside', async () => {
        saveMock.mockImplementationOnce(({errorCallback}: {errorCallback?: () => void}) => errorCallback?.());

        setStep();

        renderProperty();

        const row = await addPerson(user, 'ByteChef');

        await user.type(within(row).getByLabelText('ID'), 'ana@example.com');
        await user.tab();

        await flushSaves(1);

        expect(screen.getByText(SAVE_FAILED_TEXT)).toBeInTheDocument();

        act(() => replaceParameters({respondents: [{id: 'eva@example.com', place: 'BYTECHEF'}]}));

        await waitFor(() => expect(screen.queryByText(SAVE_FAILED_TEXT)).not.toBeInTheDocument(), {
            interval: 5,
            timeout: 5000,
        });
    });

    it('goes back to the stored entry of a row whose change failed', async () => {
        const respondents = [{id: 'ana@example.com', 'lead-note': 'kept', place: 'BYTECHEF'}];

        saveMock.mockImplementationOnce(({errorCallback}: {errorCallback?: () => void}) => errorCallback?.());

        setStep({parameters: {respondents}});

        renderProperty();

        await user.type(within(getRow(1)).getByLabelText('Name'), 'Ana');
        await user.tab();

        await flushSaves(1);

        await user.clear(within(getRow(1)).getByLabelText('ID'));
        await user.tab();

        expect(
            within(getRow(1)).getByText('Not saved yet. Enter an ID. The previous entry stays in use.')
        ).toBeInTheDocument();
        expect(saveMock).toHaveBeenCalledTimes(1);
        expect(getParameters()).toEqual({respondents});

        await user.type(within(getRow(1)).getByLabelText('ID'), 'eva@example.com');
        await user.tab();

        await waitFor(() =>
            expect(getParameters()).toEqual({
                respondents: [{id: 'eva@example.com', 'lead-note': 'kept', name: 'Ana', place: 'BYTECHEF'}],
            })
        );
    });

    it('does not say that anyone can answer when removing the last person failed', async () => {
        deleteMock.mockImplementationOnce((...parameters: Array<unknown>) => (parameters[4] as () => void)());

        setStep({parameters: {respondents: [{id: 'U1', place: 'SLACK'}]}});

        renderProperty();

        await user.click(within(getRow(1)).getByRole('button', {name: 'Remove person'}));

        expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();
        expect(screen.getByText(SAVE_FAILED_TEXT)).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Try again'}));

        await waitFor(() => expect(getParameters()).toEqual({}));

        expect(screen.getByText(ANYONE_TEXT)).toBeInTheDocument();
    });

    it.each(['WENDY', 'USERNAME', 'U123', 'U012ab3cd'])('does not take %s for a Slack user ID', async (id) => {
        setStep({channels: [slackChannel]});

        renderProperty();

        const row = await addPerson(user, 'Slack');

        await user.type(within(row).getByLabelText('ID'), id);
        await user.tab();

        expect(within(row).getByText('Not saved yet. Pick a person, or enter a Slack user ID.')).toBeInTheDocument();
        expect(saveMock).not.toHaveBeenCalled();
    });

    it('keeps a saved ID that does not look like a Slack user ID', async () => {
        setStep({channels: [slackChannel], parameters: {respondents: [{id: 'WENDY', place: 'SLACK'}]}});

        renderProperty();

        await user.type(within(getRow(1)).getByLabelText('Name'), 'Wendy');
        await user.tab();

        await waitFor(() =>
            expect(getParameters()).toEqual({respondents: [{id: 'WENDY', name: 'Wendy', place: 'SLACK'}]})
        );
    });

    it('ties the problem of a row to the field it is about', async () => {
        setStep();

        renderProperty();

        await user.click(screen.getByRole('button', {name: 'Add person'}));

        const row = getRow(1);

        const placeSelect = within(row).getByRole('combobox', {name: 'Place'});

        expect(placeSelect).toBeInvalid();
        expect(placeSelect).toHaveAccessibleDescription('Not saved yet. Choose a place and enter an ID.');
        expect(within(row).getByLabelText('ID')).toBeValid();

        await user.click(placeSelect);
        await user.click(await screen.findByRole('option', {name: 'ByteChef'}));

        const idInput = within(row).getByLabelText('ID');

        expect(placeSelect).toBeValid();
        expect(idInput).toBeInvalid();
        expect(idInput).toHaveAccessibleDescription('Not saved yet. Enter an ID.');

        await user.type(idInput, 'ana@example.com');

        expect(idInput).toBeValid();
        expect(idInput).not.toHaveAccessibleDescription();
    });

    it('removing the last person clears the setting', async () => {
        setStep({parameters: {respondents: [{id: 'U1', name: 'Ana', place: 'SLACK'}]}});

        renderProperty();

        expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();

        await user.click(within(getRow(1)).getByRole('button', {name: 'Remove person'}));

        await waitFor(() => expect(getParameters()).toEqual({}));

        expect(deleteMock.mock.lastCall?.[1]).toBe('respondents');
        expect(saveMock).not.toHaveBeenCalled();
        expect(screen.getByText(ANYONE_TEXT)).toBeInTheDocument();
    });

    it('keeps an unfinished row out of the saved list, says so, and keeps it on an unrelated save', async () => {
        setStep({parameters: {respondents: [{id: 'U1', place: 'SLACK'}]}});

        renderProperty();

        const row = await addPerson(user, 'ByteChef');

        await user.type(within(row).getByLabelText('Name'), 'Bob');
        await user.tab();

        expect(within(row).getByText('Not saved yet. Enter an ID.')).toBeInTheDocument();
        expect(saveMock).not.toHaveBeenCalled();

        act(() => replaceParameters({...getParameters(), formTitle: 'Changed'}));

        expect(within(getRow(2)).getByLabelText('Name')).toHaveValue('Bob');

        await user.type(within(getRow(1)).getByLabelText('Name'), 'Ana');
        await user.tab();

        await waitFor(() =>
            expect(getParameters()).toEqual({
                formTitle: 'Changed',
                respondents: [{id: 'U1', name: 'Ana', place: 'SLACK'}],
            })
        );

        expect(within(getRow(2)).getByLabelText('Name')).toHaveValue('Bob');
    });

    it('keeps the saved entry while its ID is being replaced', async () => {
        const respondents = [{id: 'ana@example.com', place: 'BYTECHEF'}];

        setStep({parameters: {respondents}});

        renderProperty();

        await user.clear(within(getRow(1)).getByLabelText('ID'));
        await user.tab();

        expect(
            within(getRow(1)).getByText('Not saved yet. Enter an ID. The previous entry stays in use.')
        ).toBeInTheDocument();
        expect(saveMock).not.toHaveBeenCalled();
        expect(deleteMock).not.toHaveBeenCalled();

        await user.type(within(getRow(1)).getByLabelText('ID'), 'eva@example.com');
        await user.tab();

        await waitFor(() =>
            expect(getParameters()).toEqual({respondents: [{id: 'eva@example.com', place: 'BYTECHEF'}]})
        );
    });

    it('does not keep the ID of one place for another place', async () => {
        const respondents = [{id: 'U1', place: 'SLACK'}];

        setStep({channels: [telegramChannel], parameters: {respondents}});

        renderProperty();

        await user.click(within(getRow(1)).getByRole('combobox', {name: 'Place'}));
        await user.click(await screen.findByRole('option', {name: 'Telegram'}));

        expect(within(getRow(1)).getByLabelText('ID')).toHaveValue('');
        expect(saveMock).not.toHaveBeenCalled();
        expect(getParameters()).toEqual({respondents});
    });

    it('does not add the same person twice', async () => {
        const respondents = [{id: 'ana@example.com', place: 'BYTECHEF'}];

        setStep({parameters: {respondents}});

        renderProperty();

        const row = await addPerson(user, 'ByteChef');

        await user.type(within(row).getByLabelText('ID'), 'ANA@example.com ');
        await user.tab();

        expect(within(row).getByText('Not saved. This person is already in the list.')).toBeInTheDocument();
        expect(getParameters()).toEqual({respondents});
    });

    it('does not add the same Microsoft Teams person twice', async () => {
        const respondents = [{id: '0ab1c2d3-0000-4000-8000-00000000abcd', place: 'MICROSOFT_TEAMS_BOT'}];

        setStep({channels: [teamsBotChannel], parameters: {respondents}});

        renderProperty();

        const row = await addPerson(user, 'Microsoft Teams Bot');

        await user.type(within(row).getByLabelText('ID'), '0AB1C2D3-0000-4000-8000-00000000ABCD');
        await user.tab();

        expect(within(row).getByText('Not saved. This person is already in the list.')).toBeInTheDocument();
        expect(getParameters()).toEqual({respondents});
    });

    it('shows and keeps rows with expressions and extra values written by hand', async () => {
        const respondents = [
            {id: '${trigger_1.userId}', 'lead-note': 'kept', place: 'SLACK'},
            '${trigger_1.person}',
            {id: 42, place: 'TELEGRAM'},
            {id: 'U9', place: '=inputs.place'},
        ];

        setStep({parameters: {respondents}});

        renderProperty();

        expect(within(getRow(1)).getByLabelText('ID')).toHaveValue('${trigger_1.userId}');
        expect(within(getRow(2)).getByText('${trigger_1.person}')).toBeInTheDocument();
        expect(within(getRow(3)).getByLabelText('ID')).toHaveValue('42');
        expect(within(getRow(4)).getByRole('combobox', {name: 'Place'})).toHaveTextContent('=inputs.place');

        await user.type(within(getRow(1)).getByLabelText('Name'), 'Lead');
        await user.tab();

        await waitFor(() =>
            expect(getParameters()).toEqual({
                respondents: [{...(respondents[0] as object), name: 'Lead'}, ...respondents.slice(1)],
            })
        );
    });

    it('does not carry an unfinished row over to another step', async () => {
        setStep();

        renderProperty();

        await addPerson(user, 'ByteChef');

        act(() =>
            useWorkflowNodeDetailsPanelStore.setState((state) => ({
                currentNode: {
                    ...state.currentNode!,
                    name: 'approval_2',
                    parameters: {respondents: [{id: 'U7', place: 'SLACK'}]},
                    workflowNodeName: 'approval_2',
                } as typeof state.currentNode,
            }))
        );

        expect(screen.getAllByRole('group', {name: /^Person/})).toHaveLength(1);
        expect(within(getRow(1)).getByLabelText('ID')).toHaveValue('U7');
        expect(saveMock).not.toHaveBeenCalled();
    });

    it('takes over a list changed from outside', async () => {
        setStep({parameters: {respondents: [{id: 'U1', place: 'SLACK'}]}});

        renderProperty();

        act(() => replaceParameters({respondents: [{id: 'U5', place: 'SLACK'}]}));

        await waitFor(() => expect(within(getRow(1)).getByLabelText('ID')).toHaveValue('U5'));

        expect(screen.queryByRole('group', {name: 'Person 2'})).not.toBeInTheDocument();
        expect(saveMock).not.toHaveBeenCalled();
    });

    it('does not drop a newer row when the answer to an older save arrives', async () => {
        const pendingAnswers: Array<() => void> = [];

        saveMock.mockImplementation(({path, value}: {path: string; value: unknown}) => {
            pendingAnswers.push(() => replaceParameters({...getParameters(), [path]: value}));
        });

        setStep();

        renderProperty();

        const firstRow = await addPerson(user, 'ByteChef');

        await user.type(within(firstRow).getByLabelText('ID'), 'ana@example.com');
        await user.tab();

        const secondRow = await addPerson(user, 'ByteChef');

        await user.type(within(secondRow).getByLabelText('ID'), 'bob@example.com');
        await user.tab();

        await flushSaves(2);

        act(() => pendingAnswers[0]());

        expect(within(getRow(2)).getByLabelText('ID')).toHaveValue('bob@example.com');

        act(() => pendingAnswers[1]());

        expect(getParameters()).toEqual({
            respondents: [
                {id: 'ana@example.com', place: 'BYTECHEF'},
                {id: 'bob@example.com', place: 'BYTECHEF'},
            ],
        });
        expect(screen.getAllByRole('group', {name: /^Person/})).toHaveLength(2);
    });

    it.each([[null], [[]]])('says that a stored %j fails the step and can clear it', async (respondents) => {
        setStep({parameters: {respondents}});

        renderProperty();

        expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();
        expect(screen.getByText('The saved list names nobody, so the step fails.')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Let anyone answer'}));

        await waitFor(() => expect(getParameters()).toEqual({}));

        expect(screen.getByText(ANYONE_TEXT)).toBeInTheDocument();
    });

    it('can clear a list that names nobody again after clearing it failed', async () => {
        deleteMock.mockImplementationOnce((...parameters: Array<unknown>) => (parameters[4] as () => void)());

        setStep({parameters: {respondents: []}});

        renderProperty();

        await user.click(screen.getByRole('button', {name: 'Let anyone answer'}));

        expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Try again'}));

        await waitFor(() => expect(getParameters()).toEqual({}));

        expect(screen.queryByText(SAVE_FAILED_TEXT)).not.toBeInTheDocument();
    });

    describe('places without a channel', () => {
        it('offers only ByteChef and says how to get more when the step has no channel', async () => {
            setStep();

            renderProperty();

            expect(screen.queryByText(/^To add people from/)).not.toBeInTheDocument();

            await user.click(screen.getByRole('button', {name: 'Add person'}));

            expect(await getOfferedPlaces(user, 1)).toEqual(['ByteChef']);
            expect(
                screen.getByText(
                    'To add people from Slack, Telegram, Discord, WhatsApp (Meta) or Microsoft Teams Bot, add that ' +
                        'channel to the step first.'
                )
            ).toBeInTheDocument();
        });

        it.each([
            [slackChannel, 'Slack'],
            [telegramChannel, 'Telegram'],
            [discordChannel, 'Discord'],
            [whatsAppChannel, 'WhatsApp'],
            [teamsBotChannel, 'Microsoft Teams Bot'],
        ])('offers the place of the channel %j', async (channel, label) => {
            setStep({channels: [{name: 'email_1', type: 'email/v1/email'}, channel]});

            renderProperty();

            await user.click(screen.getByRole('button', {name: 'Add person'}));

            expect(await getOfferedPlaces(user, 1)).toEqual([label, 'ByteChef']);
            expect(screen.getByText(/^To add people from/)).not.toHaveTextContent(label);
        });

        it('offers every place without the line when every channel is there', async () => {
            setStep({channels: allChannels});

            renderProperty();

            await user.click(screen.getByRole('button', {name: 'Add person'}));

            expect(await getOfferedPlaces(user, 1)).toEqual(allPlaces);
            expect(screen.queryByText(/^To add people from/)).not.toBeInTheDocument();
        });

        it('follows a channel that is added and removed', async () => {
            const respondents = [{id: '42', place: 'TELEGRAM'}];

            setStep({parameters: {respondents}});

            renderProperty();

            const warning = "This step has no Telegram channel, so this person won't be asked. Add one under Channels.";

            expect(within(getRow(1)).getByText(warning)).toBeInTheDocument();

            setChannels([telegramChannel, discordChannel]);

            expect(screen.queryByText(warning)).not.toBeInTheDocument();
            expect(await getOfferedPlaces(user, 1)).toEqual(['Telegram', 'Discord', 'ByteChef']);

            setChannels([discordChannel]);

            expect(within(getRow(1)).getByText(warning)).toBeInTheDocument();
            expect(await getOfferedPlaces(user, 1)).toEqual(['Telegram', 'Discord', 'ByteChef']);
            expect(saveMock).not.toHaveBeenCalled();
            expect(deleteMock).not.toHaveBeenCalled();
            expect(getParameters()).toEqual({respondents});
        });

        it('keeps a person without a channel when another one is added', async () => {
            setStep({parameters: {respondents: [{id: '42', place: 'TELEGRAM'}]}});

            renderProperty();

            const placeSelect = within(getRow(1)).getByRole('combobox', {name: 'Place'});

            expect(placeSelect).toHaveTextContent('Telegram');
            expect(placeSelect).toBeValid();
            expect(placeSelect).toHaveAccessibleDescription(/^This step has no Telegram channel/);

            const row = await addPerson(user, 'ByteChef');

            await user.type(within(row).getByLabelText('ID'), 'ana@example.com');
            await user.tab();

            await waitFor(() =>
                expect(getParameters()).toEqual({
                    respondents: [
                        {id: '42', place: 'TELEGRAM'},
                        {id: 'ana@example.com', place: 'BYTECHEF'},
                    ],
                })
            );

            expect(within(row).queryByText(/channel, so this person/)).not.toBeInTheDocument();
        });

        it('offers the saved place until another person is saved in its row', async () => {
            setStep({parameters: {respondents: [{id: '42', place: 'TELEGRAM'}]}});

            renderProperty();

            await user.click(within(getRow(1)).getByRole('combobox', {name: 'Place'}));
            await user.click(await screen.findByRole('option', {name: 'ByteChef'}));

            expect(await getOfferedPlaces(user, 1)).toEqual(['Telegram', 'ByteChef']);

            await user.type(within(getRow(1)).getByLabelText('ID'), 'ana@example.com');
            await user.tab();

            await flushSaves(1);

            expect(await getOfferedPlaces(user, 1)).toEqual(['ByteChef']);
        });

        it.each([
            ['approvalGate_1', ['Slack', 'ByteChef']],
            ['requestApproval_1', ['Discord', 'ByteChef']],
            ['askUserQuestion_1', ['Slack', 'ByteChef']],
            ['askUserQuestion_2', ['ByteChef']],
        ])('looks only at the channels under the %s tool of an agent', async (toolName, places) => {
            setAgentStep(toolName, {respondents: [{id: '42', place: 'TELEGRAM'}]});

            renderProperty();

            await user.click(screen.getByRole('button', {name: 'Add person'}));

            expect(await getOfferedPlaces(user, 2)).toEqual(places);
            expect(
                within(getRow(1)).getByText(
                    "This tool has no Telegram channel, so this person won't be asked. Add one under Channels."
                )
            ).toBeInTheDocument();
            expect(screen.getByText(/add that channel to the tool first\.$/)).toBeInTheDocument();
        });

        it.each([
            ['no definition', undefined],
            ['a definition that cannot be read', '{'],
            ['a definition without the step', JSON.stringify({tasks: []})],
        ])('offers every place and does not warn with %s', async (_reason, definition) => {
            setStep({parameters: {respondents: [{id: '42', place: 'TELEGRAM'}]}});

            useWorkflowDataStore.setState((state) => ({workflow: {...state.workflow, definition}}));

            renderProperty();

            expect(await getOfferedPlaces(user, 1)).toEqual(allPlaces);
            expect(screen.queryByText(/channel, so this person/)).not.toBeInTheDocument();
            expect(screen.queryByText(/^To add people from/)).not.toBeInTheDocument();
        });

        it('offers every place and does not warn for a tool that is not in the agent of the definition', async () => {
            setAgentStep('requestApproval_9', {respondents: [{id: '42', place: 'TELEGRAM'}]});

            renderProperty();

            expect(await getOfferedPlaces(user, 1)).toEqual(allPlaces);
            expect(screen.queryByText(/channel, so this person/)).not.toBeInTheDocument();
        });

        it.each(['twilio/v1/whatsApp', 'infobip/v1/whatsApp'])(
            'does not count %s as the WhatsApp channel',
            async (type) => {
                setStep({
                    channels: [{name: 'whatsApp_1', type}],
                    parameters: {respondents: [{id: '491701234567', place: 'WHATSAPP'}]},
                });

                renderProperty();

                await user.click(screen.getByRole('button', {name: 'Add person'}));

                expect(await getOfferedPlaces(user, 1)).toEqual(['WhatsApp', 'ByteChef']);
                expect(await getOfferedPlaces(user, 2)).toEqual(['ByteChef']);
                expect(
                    within(getRow(1)).getByText(
                        "This step has no WhatsApp (Meta) channel, so this person won't be asked. Add one under Channels."
                    )
                ).toBeInTheDocument();
            }
        );

        it.each([
            ['with its type', 'tools'],
            ['without its type', undefined],
        ])('finds the channels of a tool under a sub-agent %s', async (_description, clusterElementType) => {
            setAgentStep('requestApproval_2');

            useWorkflowDataStore.setState((state) => ({
                workflow: {
                    ...state.workflow,
                    definition: JSON.stringify({
                        tasks: [
                            {
                                clusterElements: {
                                    approvalChannels: [slackChannel],
                                    tools: [
                                        {
                                            clusterElements: {
                                                tools: [
                                                    {
                                                        clusterElements: {approvalChannels: [telegramChannel]},
                                                        name: 'requestApproval_2',
                                                        type: 'approval/v1/requestApproval',
                                                    },
                                                ],
                                            },
                                            name: 'subagentTool_1',
                                            type: 'aiAgentUtils/v1/subagentTool',
                                        },
                                    ],
                                },
                                name: 'aiAgent_1',
                                type: 'aiAgent/v1/chat',
                            },
                        ],
                    }),
                },
            }));

            useWorkflowNodeDetailsPanelStore.setState((state) => ({
                currentNode: {
                    ...state.currentNode!,
                    clusterElementType,
                    parentClusterRootId: 'subagentTool_1',
                    topLevelClusterRootId: 'aiAgent_1',
                } as typeof state.currentNode,
            }));

            renderProperty();

            await user.click(screen.getByRole('button', {name: 'Add person'}));

            expect(await getOfferedPlaces(user, 1)).toEqual(['Telegram', 'ByteChef']);
        });

        it.each([
            ['loop', (task: object) => ({iteratee: [task]})],
            ['condition', (task: object) => ({caseFalse: [task], caseTrue: []})],
        ])('finds the channels of a step inside a %s', async (dispatcher, toParameters) => {
            setStep({parameters: {respondents: [{id: '42', place: 'TELEGRAM'}]}});

            const task = {
                clusterElements: {approvalChannels: [discordChannel]},
                name: 'approval_1',
                type: 'approval/v1/requestApproval',
            };

            useWorkflowDataStore.setState((state) => ({
                workflow: {
                    ...state.workflow,
                    definition: JSON.stringify({
                        tasks: [{name: `${dispatcher}_1`, parameters: toParameters(task), type: `${dispatcher}/v1`}],
                    }),
                },
            }));

            renderProperty();

            expect(await getOfferedPlaces(user, 1)).toEqual(['Telegram', 'Discord', 'ByteChef']);
            expect(within(getRow(1)).getByText(/^This step has no Telegram channel/)).toBeInTheDocument();
        });

        it('does not judge an expression as place', () => {
            setStep({parameters: {respondents: [{id: 'U9', place: '=inputs.place'}, '${trigger_1.person}']}});

            renderProperty();

            expect(screen.queryByRole('status')).not.toBeInTheDocument();
        });
    });

    describe('IDs that cannot be right', () => {
        const discordText = 'A Discord ID is a number.';
        const emailText = 'A ByteChef ID is an email address.';
        const teamsText =
            'A Microsoft Teams Bot ID is an Entra object ID, such as 0ab1c2d3-0000-4000-8000-00000000abcd.';
        const telegramText = 'A Telegram ID is a number.';
        const whatsAppText = 'A WhatsApp ID is a phone number that starts with the country code, not with a zero.';

        it.each([
            ['TELEGRAM', '@ana', telegramText],
            ['TELEGRAM', '-100123', telegramText],
            ['DISCORD', 'ana#1234', discordText],
            ['DISCORD', '<@80351110224678912>', discordText],
            ['BYTECHEF', 'admin', emailText],
            ['WHATSAPP', 'ana', whatsAppText],
            ['WHATSAPP', '0170 1234567', whatsAppText],
            ['WHATSAPP', '0049 170 1234567', whatsAppText],
            ['WHATSAPP', '12345', whatsAppText],
            ['MICROSOFT_TEAMS_BOT', 'ana@example.com', teamsText],
            ['MICROSOFT_TEAMS_BOT', '29:1abc', teamsText],
        ])('warns about the saved %s ID %s', (place, id, text) => {
            setStep({channels: allChannels, parameters: {respondents: [{id, place}]}});

            renderProperty();

            expect(within(getRow(1)).getByText(text)).toBeInTheDocument();
            expect(within(getRow(1)).getByLabelText('ID')).toHaveAccessibleDescription(text);
        });

        it.each([
            ['TELEGRAM', 42],
            ['TELEGRAM', ' 42 '],
            ['DISCORD', '80351110224678912'],
            ['BYTECHEF', 'Admin@localhost'],
            ['WHATSAPP', '+49 (170) 123-4567'],
            ['WHATSAPP', 491701234567],
            ['WHATSAPP', 'tel:+6834000'],
            ['MICROSOFT_TEAMS_BOT', '0AB1C2D3-0000-0000-0000-00000000ABCD'],
            ['SLACK', 'WENDY'],
            ['TELEGRAM', '${trigger_1.userId}'],
            ['BYTECHEF', '=trigger_1.email'],
            ['WHATSAPP', '#{phone}'],
        ])('does not warn about the %s ID %s', (place, id) => {
            setStep({channels: allChannels, parameters: {respondents: [{id, place}]}});

            renderProperty();

            expect(screen.queryByRole('status')).not.toBeInTheDocument();
        });

        it('saves the entry and warns once it is saved', async () => {
            setStep({channels: [telegramChannel]});

            renderProperty();

            const row = await addPerson(user, 'Telegram');

            fireEvent.change(within(row).getByLabelText('ID'), {target: {value: '@ana'}});

            expect(within(row).queryByText(telegramText)).not.toBeInTheDocument();

            await flushSaves(1);

            expect(getParameters()).toEqual({respondents: [{id: '@ana', place: 'TELEGRAM'}]});
            expect(within(row).getByText(telegramText)).toBeInTheDocument();
            expect(within(row).getByLabelText('ID')).toBeValid();

            fireEvent.change(within(row).getByLabelText('Name'), {target: {value: 'Ana'}});

            expect(within(row).getByText(telegramText)).toBeInTheDocument();
        });
    });

    it('leaves an unrelated property called respondents to the usual list editor', async () => {
        setStep();

        renderProperty(unrelatedProperty);

        expect(screen.getByRole('button', {name: 'Add array item'})).toBeInTheDocument();
        expect(screen.queryByText(ANYONE_TEXT)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add person'})).not.toBeInTheDocument();
    });
});

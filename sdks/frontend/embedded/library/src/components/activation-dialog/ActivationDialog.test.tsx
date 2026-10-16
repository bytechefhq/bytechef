import {describe, it, expect, vi, beforeEach, afterEach} from 'vitest';
import {act, render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import ActivationDialog from './ActivationDialog';

const {useConnectDialogMock, openConnectDialogMock} = vi.hoisted(() => ({
    openConnectDialogMock: vi.fn(),
    useConnectDialogMock: vi.fn(),
}));

vi.mock('../connect-dialog/index', () => ({
    default: useConnectDialogMock,
}));

const templates = [
    {
        components: [
            {connectionRequired: true, integrationId: 5, name: 'slack', title: 'Slack'},
            {connectionRequired: false, name: 'logger', title: 'Logger'},
        ],
        id: 'wf-slack',
        inputs: [{label: 'Channel', name: 'channel', required: true}],
        label: 'Daily standup reminder',
    },
    {
        components: [{connectionRequired: true, integrationId: null, name: 'gmail', title: 'Gmail'}],
        id: 'wf-gmail',
        inputs: [],
        label: 'Mail digest',
    },
    {components: [], id: 'wf-plain', inputs: [], label: 'Plain'},
    {
        components: [{connectionRequired: true, integrationId: 5, name: 'slack', provided: true, title: 'Slack'}],
        id: 'wf-provided',
        inputs: [{label: 'Note', name: 'note'}],
        label: 'Provided automation',
    },
    {
        components: [{connectionRequired: true, integrationId: 5, name: 'slack', provided: true, title: 'Slack'}],
        id: 'wf-provided-only',
        inputs: [],
        label: 'Provided connection only',
    },
    {
        components: [{connectionRequired: true, integrationId: 5, name: 'slack', title: 'Slack'}],
        id: 'wf-slack-channel',
        inputs: [
            {
                componentReference: {componentName: 'slack', componentVersion: 1, groupName: 'channel'},
                label: 'Channel',
                name: 'channel',
                required: true,
            },
        ],
        label: 'Slack digest',
    },
    {
        components: [],
        id: 'wf-unconnected-channel',
        inputs: [
            {
                componentReference: {componentName: 'slack', componentVersion: 1, groupName: 'channel'},
                label: 'Channel',
                name: 'channel',
                required: true,
            },
        ],
        label: 'Unconnected digest',
    },
    {components: [], id: 'wf-code', inputs: [], kind: 'REFERENCE', label: 'Code workflow'},
    {components: [], id: 'wf-hidden', inputs: [], label: 'Hidden from the hub'},
    {components: [], id: 'wf-many', inputs: [], label: 'Agent template', multipleCopiesAllowed: true},
    {
        components: [{connectionRequired: true, integrationId: 5, name: 'slack', title: 'Slack'}],
        id: 'wf-copy-only',
        inputs: [{label: 'Channel', name: 'channel', required: true}],
        label: 'Copy only template',
        referencesAllowed: false,
    },
    {
        components: [],
        id: 'wf-copy-only-many',
        inputs: [],
        label: 'Copy only, many copies',
        multipleCopiesAllowed: true,
        referencesAllowed: false,
    },
];

const WORKFLOW_TEMPLATE_URL_PATTERN = /\/automation\/workflow-templates\/([^/]+)$/;

type FetchCall = {body?: string; method: string; url: string};

const calls: FetchCall[] = [];

const respond = (status: number, body: unknown) => ({
    headers: {get: () => null},
    json: () => Promise.resolve(body),
    ok: status < 400,
    status,
});

let connections: Array<{componentName: string; id: number; name: string}> = [];
let connectionsStatus = 200;
let deprovisionStatus = 200;
let provisionGate: Promise<void> | undefined;
let enableResponse: {body: unknown; status: number} = {body: {}, status: 200};
let componentInputOptionsByConnectionId: Record<number, Array<{label: string; value: string}>> = {};
let provisionResponse: {body: unknown; status: number} = {body: {}, status: 200};
let workflowsResponse: {body: unknown; status: number} = {body: [], status: 200};
let workflowsFailuresLeft = 0;
let copyResponse: {body: unknown; status: number} = {body: 'wf-copy', status: 200};

const installFetch = () => {
    global.fetch = vi.fn(async (url: string, init?: RequestInit) => {
        const method = init?.method ?? 'GET';

        calls.push({body: init?.body as string | undefined, method, url});

        const workflowTemplateMatch = method === 'GET' ? WORKFLOW_TEMPLATE_URL_PATTERN.exec(url) : null;

        if (workflowTemplateMatch) {
            const template = templates.find(
                (workflowTemplate) => workflowTemplate.id === decodeURIComponent(workflowTemplateMatch[1])
            );

            return template ? respond(200, template) : respond(404, {});
        }

        if (url.includes('/components/slack/connections')) {
            return respond(connectionsStatus, connections);
        }

        if (url.endsWith('/automation/workflows') && method === 'GET') {
            if (workflowsFailuresLeft > 0) {
                workflowsFailuresLeft -= 1;

                return respond(500, {});
            }

            return respond(workflowsResponse.status, workflowsResponse.body);
        }

        if (url.endsWith('/provision') && method === 'POST') {
            await provisionGate;

            return respond(provisionResponse.status, provisionResponse.body);
        }

        if (url.endsWith('/provision') && method === 'DELETE') {
            return respond(deprovisionStatus, {});
        }

        if (url.endsWith('/enable') && method === 'POST') {
            return respond(enableResponse.status, enableResponse.body);
        }

        if (url.endsWith('/automation/component-input-options') && method === 'POST') {
            const {connectionId} = JSON.parse(init?.body as string) as {connectionId: number};

            return respond(200, componentInputOptionsByConnectionId[connectionId] ?? []);
        }

        if (url.endsWith('/copy') && method === 'POST') {
            return respond(copyResponse.status, copyResponse.body);
        }

        return respond(200, {});
    }) as unknown as typeof fetch;
};

const renderDialog = (overrides: Partial<React.ComponentProps<typeof ActivationDialog>> = {}) =>
    render(
        <ActivationDialog
            baseUrl="https://api.example.com"
            environment="PRODUCTION"
            jwtToken="ey"
            onClose={vi.fn()}
            workflowTemplateId="wf-slack"
            {...overrides}
        />
    );

describe('ActivationDialog', () => {
    beforeEach(() => {
        calls.length = 0;
        connections = [];
        connectionsStatus = 200;
        deprovisionStatus = 200;
        provisionGate = undefined;
        enableResponse = {body: {}, status: 200};
        provisionResponse = {body: {}, status: 200};
        workflowsResponse = {body: [], status: 200};
        workflowsFailuresLeft = 0;
        copyResponse = {body: 'wf-copy', status: 200};
        componentInputOptionsByConnectionId = {};
        installFetch();
        useConnectDialogMock.mockReturnValue({closeDialog: vi.fn(), openDialog: openConnectDialogMock});
        vi.spyOn(console, 'error').mockImplementation(() => {});
    });

    afterEach(() => {
        vi.restoreAllMocks();
        useConnectDialogMock.mockReset();
        openConnectDialogMock.mockReset();
    });

    it('shows an error state when the template id is unknown', async () => {
        renderDialog({workflowTemplateId: 'nope'});

        expect(await screen.findByText(/could not be found/i)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Next'})).not.toBeInTheDocument();
    });

    it('lists only connection-requiring components and gates Next on a selection', async () => {
        connections = [{componentName: 'slack', id: 9, name: 'Team Slack'}];

        renderDialog();

        const row = await screen.findByTestId('connect-row-slack');

        expect(screen.queryByTestId('connect-row-logger')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();

        await within(row).findByRole('option', {name: 'Team Slack'});

        await userEvent.selectOptions(within(row).getByRole('combobox'), '9');

        expect(screen.getByRole('button', {name: 'Next'})).toBeEnabled();
    });

    it('opens ConnectDialog for the component integration and selects the connection it reports', async () => {
        renderDialog();

        const row = await screen.findByTestId('connect-row-slack');

        connections = [{componentName: 'slack', id: 11, name: 'New Slack'}];

        await userEvent.click(within(row).getByRole('button', {name: 'Connect'}));

        await waitFor(() => expect(openConnectDialogMock).toHaveBeenCalled());

        const connectProps = useConnectDialogMock.mock.calls[useConnectDialogMock.mock.calls.length - 1][0];

        expect(connectProps.integrationId).toBe('5');
        expect(connectProps.connectionOnly).toBe(true);

        await act(async () => connectProps.onConnected(42, 11));

        await waitFor(() => expect(within(row).getByRole('combobox')).toHaveValue('11'));
        expect(screen.getByRole('button', {name: 'Next'})).toBeEnabled();
    });

    it('tells the user when the component integration is not set up and blocks Next', async () => {
        renderDialog({workflowTemplateId: 'wf-gmail'});

        expect(await screen.findByText(/Gmail isn't set up yet/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Connect'})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();
    });

    it('hides Connect when connection creation is not allowed', async () => {
        renderDialog({connectionCreationAllowed: false});

        await screen.findByTestId('connect-row-slack');

        expect(screen.queryByRole('button', {name: 'Connect'})).not.toBeInTheDocument();
    });

    it('provisions with the selected connections and inputs, enables, and reports the uuid', async () => {
        connections = [{componentName: 'slack', id: 9, name: 'Team Slack'}];

        const onActivated = vi.fn();
        const onClose = vi.fn();

        renderDialog({onActivated, onClose});

        const row = await screen.findByTestId('connect-row-slack');

        await within(row).findByRole('option', {name: 'Team Slack'});

        await userEvent.selectOptions(within(row).getByRole('combobox'), '9');
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));
        await userEvent.type(screen.getByLabelText(/Channel/), '#general');
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));
        await userEvent.click(screen.getByRole('button', {name: 'Activate'}));

        await waitFor(() => expect(onActivated).toHaveBeenCalledWith('wf-slack'));

        const provision = calls.find(
            (call) => call.url.endsWith('/workflow-templates/wf-slack/provision') && call.method === 'POST'
        );
        const enable = calls.find((call) => call.url.endsWith('/workflows/wf-slack/enable') && call.method === 'POST');

        expect(JSON.parse(provision!.body!)).toEqual({connections: {slack: 9}, inputs: {channel: '#general'}});
        expect(enable!.body).toBeUndefined();
        expect(calls.indexOf(provision!)).toBeLessThan(calls.indexOf(enable!));
        expect(onClose).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('button', {name: 'Done'})).not.toBeInTheDocument();
    });

    it('returns to Connect and highlights the component the server reports missing, after deprovisioning', async () => {
        connections = [{componentName: 'slack', id: 9, name: 'Team Slack'}];
        provisionResponse = {body: {missingConnectionComponentName: 'slack'}, status: 409};

        renderDialog({workflowTemplateId: 'wf-slack'});

        const row = await screen.findByTestId('connect-row-slack');

        await within(row).findByRole('option', {name: 'Team Slack'});

        await userEvent.selectOptions(within(row).getByRole('combobox'), '9');
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));
        await userEvent.type(screen.getByLabelText(/Channel/), '#general');
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));
        await userEvent.click(screen.getByRole('button', {name: 'Activate'}));

        expect(await screen.findByText(/Connect Slack to continue/)).toBeInTheDocument();
        expect(
            calls.some(
                (call) => call.url.endsWith('/workflow-templates/wf-slack/provision') && call.method === 'DELETE'
            )
        ).toBe(true);
        expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();
    });

    it('does not require, show a picker for or send the connection the administrator provides', async () => {
        const onActivated = vi.fn();

        renderDialog({onActivated, workflowTemplateId: 'wf-provided'});

        expect(await screen.findByLabelText(/Note/)).toBeInTheDocument();
        expect(screen.queryByTestId('connect-row-slack')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Next'})).toBeEnabled();

        await userEvent.type(screen.getByLabelText(/Note/), 'hello');
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));

        expect(
            within(screen.getByTestId('provided-row-slack')).getByText('Provided by your administrator')
        ).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Activate'}));

        await waitFor(() => expect(onActivated).toHaveBeenCalledWith('wf-provided'));

        const provision = calls.find(
            (call) => call.url.endsWith('/workflow-templates/wf-provided/provision') && call.method === 'POST'
        );

        expect(JSON.parse(provision!.body!)).toEqual({connections: {}, inputs: {note: 'hello'}});
        expect(calls.some((call) => call.url.includes('/components/slack/connections'))).toBe(false);
    });

    it('starts on activate and lists a provided connection when nothing else needs the user', async () => {
        renderDialog({workflowTemplateId: 'wf-provided-only'});

        const row = await screen.findByTestId('provided-row-slack');

        expect(within(row).getByText('Provided by your administrator')).toBeInTheDocument();
        expect(screen.getByText(/Everything is ready/)).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Activate'})).toBeEnabled();
    });

    it('activates a template of a project hidden from the hub, read by its uuid', async () => {
        const onActivated = vi.fn();

        renderDialog({onActivated, workflowTemplateId: 'wf-hidden'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        await waitFor(() => expect(onActivated).toHaveBeenCalledWith('wf-hidden'));
        expect(calls.some((call) => call.url.endsWith('/automation/projects'))).toBe(false);
        expect(
            calls.some(
                (call) =>
                    call.method === 'GET' &&
                    call.url === 'https://api.example.com/api/embedded/v1/automation/workflow-templates/wf-hidden'
            )
        ).toBe(true);
        expect(
            calls.some((call) => call.method === 'POST' && call.url.endsWith('/workflow-templates/wf-hidden/provision'))
        ).toBe(true);
    });

    it('explains a locked provided connection instead of the generic failure', async () => {
        provisionResponse = {body: {providedComponentName: 'slack'}, status: 409};

        renderDialog({workflowTemplateId: 'wf-provided'});

        await screen.findByLabelText(/Note/);
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));
        await userEvent.click(screen.getByRole('button', {name: 'Activate'}));

        expect(await screen.findByText(/administrator already provides/)).toBeInTheDocument();
        expect(screen.queryByText('Something went wrong. Please try again.')).not.toBeInTheDocument();
    });

    const isDeprovision = (call: FetchCall) =>
        call.url.endsWith('/workflow-templates/wf-plain/provision') && call.method === 'DELETE';

    it('keeps an automation activated elsewhere after the dialog opened when activating it fails', async () => {
        provisionResponse = {body: {missingConnectionComponentName: 'slack'}, status: 409};

        renderDialog({workflowTemplateId: 'wf-plain'});

        const activateButton = await screen.findByRole('button', {name: 'Activate'});

        workflowsResponse = {
            body: [
                {automationUuid: 'wf-other', kind: 'REFERENCE', name: 'Other', tasks: []},
                {automationUuid: 'wf-plain', kind: 'REFERENCE', name: 'Plain', tasks: []},
            ],
            status: 200,
        };

        await userEvent.click(activateButton);

        expect(await screen.findByRole('alert')).toBeInTheDocument();
        expect(calls.some(isDeprovision)).toBe(false);
    });

    it('removes a first activation that failed to enable', async () => {
        enableResponse = {body: {}, status: 500};
        workflowsResponse = {
            body: [{copiedFromWorkflowUuid: 'wf-plain', kind: 'COPY', name: 'Plain copy', tasks: []}],
            status: 200,
        };

        renderDialog({workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        expect(await screen.findByText('Something went wrong. Please try again.')).toBeInTheDocument();
        await waitFor(() => expect(calls.some(isDeprovision)).toBe(true));
    });

    it('removes a first activation when only another template was activated before', async () => {
        enableResponse = {body: {}, status: 500};
        workflowsResponse = {
            body: [{automationUuid: 'wf-other', kind: 'REFERENCE', name: 'Other', tasks: []}],
            status: 200,
        };

        renderDialog({workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        await waitFor(() => expect(calls.some(isDeprovision)).toBe(true));
    });

    it('does not provision when it cannot tell whether the automation existed before', async () => {
        workflowsResponse = {body: {}, status: 500};

        renderDialog({workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        expect(await screen.findByText('Could not check your automations. Please try again.')).toBeInTheDocument();
        expect(calls.some((call) => call.url.endsWith('/provision'))).toBe(false);
    });

    it('says so when a failed first activation could not be undone', async () => {
        enableResponse = {body: {}, status: 500};
        deprovisionStatus = 500;

        renderDialog({workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        expect(await screen.findByText(/could not be fully undone/)).toBeInTheDocument();
    });

    it('says the settings were saved when an automation activated elsewhere meanwhile fails to enable', async () => {
        enableResponse = {body: {}, status: 500};

        renderDialog({workflowTemplateId: 'wf-plain'});

        const activateButton = await screen.findByRole('button', {name: 'Activate'});

        workflowsResponse = {
            body: [{automationUuid: 'wf-plain', kind: 'REFERENCE', name: 'Plain', tasks: []}],
            status: 200,
        };

        await userEvent.click(activateButton);

        expect(
            await screen.findByText(/settings were saved, but the automation could not be switched on/)
        ).toBeInTheDocument();
        expect(calls.some(isDeprovision)).toBe(false);
    });

    describe('editing an automation the user already activated', () => {
        const existingSlackReference = (overrides: Record<string, unknown> = {}) => ({
            body: [
                {
                    automationUuid: 'wf-slack',
                    connections: {slack: 9},
                    inputValues: {channel: '#general'},
                    kind: 'REFERENCE',
                    name: 'Daily standup reminder',
                    tasks: [],
                    ...overrides,
                },
            ],
            status: 200,
        });

        beforeEach(() => {
            connections = [
                {componentName: 'slack', id: 9, name: 'Team Slack'},
                {componentName: 'slack', id: 10, name: 'Ops Slack'},
            ];
        });

        it('shows the webhook URL of an activated automation that starts with a webhook', async () => {
            const webhookUrl = 'https://bytechef.example.com/webhooks/abc';

            workflowsResponse = existingSlackReference({staticWebhookUrl: webhookUrl});

            renderDialog();

            expect(await screen.findByText(webhookUrl)).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'About the webhook URL'})).toHaveAccessibleDescription(
                /start this automation/
            );
            expect(screen.getByRole('button', {name: 'Copy webhook URL'})).toBeInTheDocument();
        });

        it('offers Done instead of Save when the activated automation has nothing to set up', async () => {
            const onClose = vi.fn();

            workflowsResponse = {body: [{automationUuid: 'wf-plain', kind: 'REFERENCE'}], status: 200};

            renderDialog({onClose, workflowTemplateId: 'wf-plain'});

            expect(await screen.findByText('This automation has nothing to set up.')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Save'})).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Deactivate'})).toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Done'}));

            expect(onClose).toHaveBeenCalled();
            expect(calls.filter((call) => call.method !== 'GET')).toHaveLength(0);
        });

        it('shows no webhook URL for an activated automation without one', async () => {
            workflowsResponse = existingSlackReference();

            renderDialog();

            await screen.findByTestId('connect-row-slack');

            expect(screen.queryByText('WEBHOOK URL')).not.toBeInTheDocument();
        });

        it('opens with the connections and inputs the user chose, and offers Save instead of Activate', async () => {
            workflowsResponse = existingSlackReference();

            renderDialog();

            const row = await screen.findByTestId('connect-row-slack');

            await within(row).findByRole('option', {name: 'Team Slack'});

            expect(within(row).getByRole('combobox')).toHaveValue('9');

            await userEvent.click(screen.getByRole('button', {name: 'Next'}));

            expect(screen.getByLabelText(/Channel/)).toHaveValue('#general');

            await userEvent.click(screen.getByRole('button', {name: 'Next'}));

            expect(screen.getByRole('button', {name: 'Save'})).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Activate'})).not.toBeInTheDocument();
        });

        it('sends only the changed connection and never switches the automation on', async () => {
            workflowsResponse = existingSlackReference();

            const onActivated = vi.fn();
            const onClose = vi.fn();
            const onSaved = vi.fn();

            renderDialog({onActivated, onClose, onSaved});

            const row = await screen.findByTestId('connect-row-slack');

            await within(row).findByRole('option', {name: 'Ops Slack'});

            await userEvent.selectOptions(within(row).getByRole('combobox'), '10');
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            await waitFor(() => expect(onSaved).toHaveBeenCalledWith('wf-slack'));

            const provision = calls.find(
                (call) => call.url.endsWith('/workflow-templates/wf-slack/provision') && call.method === 'POST'
            );

            expect(JSON.parse(provision!.body!)).toEqual({connections: {slack: 10}});
            expect(calls.some((call) => call.url.endsWith('/enable'))).toBe(false);
            expect(onActivated).not.toHaveBeenCalled();
            expect(onClose).toHaveBeenCalledTimes(1);
        });

        it('sends the inputs when one of them changed', async () => {
            workflowsResponse = existingSlackReference();

            const onSaved = vi.fn();

            renderDialog({onSaved});

            await within(await screen.findByTestId('connect-row-slack')).findByRole('option', {name: 'Team Slack'});
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));

            const channelInput = screen.getByLabelText(/Channel/);

            await userEvent.clear(channelInput);
            await userEvent.type(channelInput, '#random');
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            await waitFor(() => expect(onSaved).toHaveBeenCalledWith('wf-slack'));

            const provision = calls.find(
                (call) => call.url.endsWith('/workflow-templates/wf-slack/provision') && call.method === 'POST'
            );

            expect(JSON.parse(provision!.body!)).toEqual({inputs: {channel: '#random'}});
        });

        it('closes without a request when nothing changed', async () => {
            workflowsResponse = existingSlackReference();

            const onClose = vi.fn();
            const onSaved = vi.fn();

            renderDialog({onClose, onSaved});

            await within(await screen.findByTestId('connect-row-slack')).findByRole('option', {name: 'Team Slack'});
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            expect(onClose).toHaveBeenCalledTimes(1);
            expect(onSaved).not.toHaveBeenCalled();
            expect(calls.some((call) => call.url.endsWith('/provision'))).toBe(false);
        });

        it('asks for a connection the automation is missing and keeps the automation when saving fails', async () => {
            workflowsResponse = existingSlackReference({connections: {}});
            provisionResponse = {body: {missingConnectionComponentName: 'slack'}, status: 409};

            renderDialog();

            const row = await screen.findByTestId('connect-row-slack');

            await within(row).findByRole('option', {name: 'Team Slack'});

            expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();

            await userEvent.selectOptions(within(row).getByRole('combobox'), '9');
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            expect(await screen.findByText('Connect Slack to continue')).toBeInTheDocument();
            expect(calls.some(isDeprovision)).toBe(false);
        });

        it('opens to activate when it cannot tell whether the automation is already active', async () => {
            workflowsResponse = {body: {}, status: 500};

            renderDialog({workflowTemplateId: 'wf-plain'});

            expect(await screen.findByRole('button', {name: 'Activate'})).toBeInTheDocument();
        });
    });

    it('keeps the automation on when the host onActivated callback throws', async () => {
        const onActivated = vi.fn(() => {
            throw new Error('host bug');
        });

        const onClose = vi.fn();

        renderDialog({onActivated, onClose, workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
        expect(onActivated).toHaveBeenCalledWith('wf-plain');
        expect(calls.some(isDeprovision)).toBe(false);
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('refuses a second Activate click while activating', async () => {
        let releaseProvision: () => void = () => {};

        provisionGate = new Promise((resolve) => {
            releaseProvision = resolve;
        });

        const onClose = vi.fn();

        renderDialog({onClose, workflowTemplateId: 'wf-plain'});

        const activateButton = await screen.findByRole('button', {name: 'Activate'});

        await userEvent.click(activateButton);

        await waitFor(() => expect(activateButton).toBeDisabled());

        await userEvent.click(activateButton);

        await act(async () => releaseProvision());

        await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
        expect(calls.filter((call) => call.url.endsWith('/provision') && call.method === 'POST')).toHaveLength(1);
    });

    it('asks the user to reload when the session has expired', async () => {
        provisionResponse = {body: {}, status: 401};

        renderDialog({workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        expect(await screen.findByText(/session has expired/)).toBeInTheDocument();
    });

    it('shows when the accounts could not be loaded and loads them again on Retry', async () => {
        connectionsStatus = 500;

        renderDialog();

        const row = await screen.findByTestId('connect-row-slack');

        expect(await within(row).findByText("Couldn't load your Slack accounts.")).toBeInTheDocument();

        connectionsStatus = 200;
        connections = [{componentName: 'slack', id: 9, name: 'Team Slack'}];

        await userEvent.click(within(row).getByRole('button', {name: 'Retry'}));

        expect(await within(row).findByRole('option', {name: 'Team Slack'})).toBeInTheDocument();
        expect(within(row).queryByText("Couldn't load your Slack accounts.")).not.toBeInTheDocument();
    });

    it('is a labelled modal dialog', async () => {
        renderDialog({workflowTemplateId: 'wf-plain'});

        await screen.findByRole('button', {name: 'Activate'});

        const dialog = screen.getByRole('dialog', {name: 'Plain'});

        expect(dialog).toHaveAttribute('aria-modal', 'true');
    });

    it('shows a generic error on any other failure', async () => {
        provisionResponse = {body: {}, status: 500};

        renderDialog({workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

        expect(await screen.findByText('Something went wrong. Please try again.')).toBeInTheDocument();
    });

    it('does not offer Edit workflow for a code-workflow (REFERENCE) template', async () => {
        renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-code'});

        expect(await screen.findByRole('button', {name: 'Activate'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Edit workflow'})).not.toBeInTheDocument();
    });

    it('offers Edit workflow for a template without a kind', async () => {
        renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-plain'});

        expect(await screen.findByRole('button', {name: 'Edit workflow'})).toBeInTheDocument();
    });

    it('labels the edit button Create a copy for a template that allows many copies', async () => {
        renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-many'});

        expect(await screen.findByRole('button', {name: 'Create a copy'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Edit workflow'})).not.toBeInTheDocument();
    });

    it('offers Edit workflow only when a handler is given, copies the template and hands over the uuid', async () => {
        renderDialog({workflowTemplateId: 'wf-plain'});

        await screen.findByRole('button', {name: 'Activate'});

        expect(screen.queryByRole('button', {name: 'Edit workflow'})).not.toBeInTheDocument();

        const onEditWorkflow = vi.fn();
        const onClose = vi.fn();

        renderDialog({onClose, onEditWorkflow, workflowTemplateId: 'wf-plain'});

        await userEvent.click((await screen.findAllByRole('button', {name: 'Edit workflow'}))[0]);

        await waitFor(() => expect(onEditWorkflow).toHaveBeenCalledWith('wf-copy'));
        expect(onClose).toHaveBeenCalled();
    });

    describe('copy only template', () => {
        it('offers only a copy, without the connect step or Activate', async () => {
            const onEditWorkflow = vi.fn();
            const onClose = vi.fn();

            renderDialog({onClose, onEditWorkflow, workflowTemplateId: 'wf-copy-only'});

            const copyButton = await screen.findByRole('button', {name: 'Edit workflow'});

            expect(copyButton.className).toContain('buttonPrimary');
            expect(screen.queryByRole('button', {name: 'Activate'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Next'})).not.toBeInTheDocument();
            expect(screen.queryByText('Connect the accounts this automation needs.')).not.toBeInTheDocument();

            await userEvent.click(copyButton);

            await waitFor(() => expect(onEditWorkflow).toHaveBeenCalledWith('wf-copy'));
            expect(onClose).toHaveBeenCalled();
            expect(calls.some((call) => call.url.endsWith('/provision'))).toBe(false);
        });

        it('labels the copy button Create a copy when many copies are allowed', async () => {
            renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-copy-only-many'});

            const copyButton = await screen.findByRole('button', {name: 'Create a copy'});

            expect(copyButton.className).toContain('buttonPrimary');
            expect(screen.queryByRole('button', {name: 'Edit workflow'})).not.toBeInTheDocument();
        });

        it('explains that the app offers no copy when no edit handler is given', async () => {
            renderDialog({workflowTemplateId: 'wf-copy-only'});

            expect(
                await screen.findByText('This automation can only be added as a copy, which this app does not offer.')
            ).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Activate'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Next'})).not.toBeInTheDocument();
        });

        it('keeps Save and Deactivate for a reference the user already holds', async () => {
            connections = [{componentName: 'slack', id: 7, name: 'Team Slack'}];
            workflowsResponse = {
                body: [
                    {
                        automationUuid: 'wf-copy-only',
                        connections: {slack: 7},
                        inputValues: {channel: 'general'},
                        kind: 'REFERENCE',
                    },
                ],
                status: 200,
            };

            renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-copy-only'});

            expect(await screen.findByRole('button', {name: 'Deactivate'})).toBeInTheDocument();
            expect(screen.getByText('Choose the accounts this automation uses.')).toBeInTheDocument();
            expect(
                screen.queryByText('This automation can only be added as a copy, which this app does not offer.')
            ).not.toBeInTheDocument();
        });

        it('shows the regular steps when it cannot tell whether the user holds the reference', async () => {
            workflowsFailuresLeft = 1;

            renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-copy-only'});

            expect(await screen.findByText('Connect the accounts this automation needs.')).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Next'})).toBeInTheDocument();
        });

        it('says the automation can only be added as a copy when the server refuses a reference', async () => {
            workflowsFailuresLeft = 1;
            provisionResponse = {
                body: {
                    errorKey: 103,
                    inputParameters: {workflowUuid: 'wf-copy-only-many'},
                    status: 400,
                },
                status: 400,
            };

            renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-copy-only-many'});

            await userEvent.click(await screen.findByRole('button', {name: 'Activate'}));

            expect(await screen.findByText('This automation can only be added as a copy.')).toBeInTheDocument();
        });

        it('behaves as before when the template does not say whether references are allowed', async () => {
            renderDialog({onEditWorkflow: vi.fn(), workflowTemplateId: 'wf-plain'});

            expect(await screen.findByRole('button', {name: 'Activate'})).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Edit workflow'}).className).toContain('buttonSecondary');
        });
    });

    const alreadyCopiedBody = {
        detail: 'Automation workflow template wf-plain is already copied',
        entityClass: 'ConnectedUserProjectWorkflow',
        errorKey: 100,
        inputParameters: {copiedWorkflowUuid: 'wf-existing'},
        status: 400,
    };

    it('opens the existing copy when the template was already copied', async () => {
        copyResponse = {body: alreadyCopiedBody, status: 400};

        const onEditWorkflow = vi.fn();
        const onClose = vi.fn();

        renderDialog({onClose, onEditWorkflow, workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Edit workflow'}));

        await waitFor(() => expect(onEditWorkflow).toHaveBeenCalledWith('wf-existing'));
        expect(onClose).toHaveBeenCalled();
        expect(screen.queryByText('Something went wrong. Please try again.')).not.toBeInTheDocument();
    });

    it('shows the generic error for a different 400 on copy', async () => {
        copyResponse = {body: {...alreadyCopiedBody, errorKey: 101}, status: 400};

        const onEditWorkflow = vi.fn();

        renderDialog({onEditWorkflow, workflowTemplateId: 'wf-plain'});

        await userEvent.click(await screen.findByRole('button', {name: 'Edit workflow'}));

        expect(await screen.findByText('Something went wrong. Please try again.')).toBeInTheDocument();
        expect(onEditWorkflow).not.toHaveBeenCalled();
    });

    it('closes on Escape, but not while the connect form is open', async () => {
        const onClose = vi.fn();

        renderDialog({onClose});

        const row = await screen.findByTestId('connect-row-slack');

        await userEvent.click(within(row).getByRole('button', {name: 'Connect'}));
        await waitFor(() => expect(openConnectDialogMock).toHaveBeenCalled());

        await userEvent.keyboard('{Escape}');

        expect(onClose).not.toHaveBeenCalled();

        const connectProps = useConnectDialogMock.mock.calls[useConnectDialogMock.mock.calls.length - 1][0];

        await act(async () => connectProps.onClose());

        await userEvent.keyboard('{Escape}');

        expect(onClose).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['after', false],
        ['before', true],
    ])('stays open on Escape when the connect dialog listener runs %s it', async (_order, capture) => {
        const onClose = vi.fn();
        const {rerender} = renderDialog({onClose});

        const row = await screen.findByTestId('connect-row-slack');

        await userEvent.click(within(row).getByRole('button', {name: 'Connect'}));
        await waitFor(() => expect(openConnectDialogMock).toHaveBeenCalled());

        const connectProps = useConnectDialogMock.mock.calls[useConnectDialogMock.mock.calls.length - 1][0];
        const simulateConnectDialogEscape = (event: KeyboardEvent) => {
            if (event.key === 'Escape') {
                connectProps.onClose();
            }
        };

        window.addEventListener('keydown', simulateConnectDialogEscape, {capture});

        const inlineOnClose = vi.fn();

        rerender(
            <ActivationDialog
                baseUrl="https://api.example.com"
                environment="PRODUCTION"
                jwtToken="ey"
                onClose={inlineOnClose}
                workflowTemplateId="wf-slack"
            />
        );

        await userEvent.keyboard('{Escape}');

        window.removeEventListener('keydown', simulateConnectDialogEscape, {capture});

        expect(onClose).not.toHaveBeenCalled();
        expect(inlineOnClose).not.toHaveBeenCalled();

        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 0));
        });
    });

    it('renders Powered by ByteChef inside the footer', async () => {
        renderDialog();

        const footer = await screen.findByRole('contentinfo');

        expect(within(footer).getByText(/Powered by/)).toBeInTheDocument();
    });
    describe('Connect', () => {
        it('is offered while the user has not connected the integration', async () => {
            renderDialog({workflowTemplateId: 'wf-slack'});

            const row = await screen.findByTestId('connect-row-slack');

            expect(await within(row).findByRole('button', {name: 'Connect'})).toBeInTheDocument();
        });

        it('stays offered once the user has a working connection, to add another account', async () => {
            connections = [{componentName: 'slack', id: 9, name: 'Team Slack'}];

            renderDialog({workflowTemplateId: 'wf-slack'});

            const row = await screen.findByTestId('connect-row-slack');

            await within(row).findByRole('option', {name: 'Team Slack'});

            expect(within(row).getByRole('button', {name: 'Connect'})).toBeInTheDocument();
        });

        it('asks the connect dialog for a new connection', async () => {
            renderDialog({workflowTemplateId: 'wf-slack'});

            const row = await screen.findByTestId('connect-row-slack');

            await userEvent.click(await within(row).findByRole('button', {name: 'Connect'}));

            await waitFor(() =>
                expect(useConnectDialogMock).toHaveBeenCalledWith(
                    expect.objectContaining({connectionOnly: true, newConnection: true})
                )
            );
        });
    });

    describe('an input that references a component input', () => {
        const optionCalls = () =>
            calls.filter((call) => call.url.endsWith('/automation/component-input-options') && call.method === 'POST');

        const pickSlackConnection = async (connectionId: string) => {
            const row = await screen.findByTestId('connect-row-slack');

            await within(row).findByRole('option', {name: 'Team Slack'});

            await userEvent.selectOptions(within(row).getByRole('combobox'), connectionId);
        };

        beforeEach(() => {
            connections = [
                {componentName: 'slack', id: 9, name: 'Team Slack'},
                {componentName: 'slack', id: 10, name: 'Other Slack'},
            ];
            componentInputOptionsByConnectionId = {
                9: [
                    {label: '#general', value: 'C1'},
                    {label: '#random', value: 'C2'},
                ],
                10: [{label: '#other', value: 'C9'}],
            };
        });

        it('loads its options with the connection picked for the component and provisions the chosen value', async () => {
            const onActivated = vi.fn();

            renderDialog({onActivated, workflowTemplateId: 'wf-slack-channel'});

            await pickSlackConnection('9');
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));

            const select = screen.getByLabelText(/Channel/);

            await within(select).findByRole('option', {name: '#random'});

            expect(JSON.parse(optionCalls()[0].body!)).toEqual({
                componentName: 'slack',
                componentVersion: 1,
                connectionId: 9,
                groupName: 'channel',
                lookupDependsOnValues: {},
                propertyName: 'channel',
            });
            expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();

            await userEvent.selectOptions(select, 'C2');
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));
            await userEvent.click(screen.getByRole('button', {name: 'Activate'}));

            await waitFor(() => expect(onActivated).toHaveBeenCalledWith('wf-slack-channel'));

            const provision = calls.find(
                (call) => call.url.endsWith('/workflow-templates/wf-slack-channel/provision') && call.method === 'POST'
            );

            expect(JSON.parse(provision!.body!)).toEqual({connections: {slack: 9}, inputs: {channel: 'C2'}});
        });

        it('reloads its options and clears its value when another connection is picked', async () => {
            renderDialog({workflowTemplateId: 'wf-slack-channel'});

            await pickSlackConnection('9');
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));

            await within(screen.getByLabelText(/Channel/)).findByRole('option', {name: '#general'});

            await userEvent.selectOptions(screen.getByLabelText(/Channel/), 'C1');
            await userEvent.click(screen.getByRole('button', {name: 'Back'}));
            await pickSlackConnection('10');
            await userEvent.click(screen.getByRole('button', {name: 'Next'}));

            const select = screen.getByLabelText(/Channel/);

            await within(select).findByRole('option', {name: '#other'});

            expect(within(select).queryByRole('option', {name: '#general'})).not.toBeInTheDocument();
            expect(JSON.parse(optionCalls()[optionCalls().length - 1].body!).connectionId).toBe(10);
            expect(select).toHaveValue('');
            expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();
        });

        it('stays disabled with a hint until a connection for the component is picked', async () => {
            renderDialog({workflowTemplateId: 'wf-unconnected-channel'});

            const select = await screen.findByLabelText(/Channel/);

            expect(select).toBeDisabled();
            expect(screen.getByText('Pick a slack connection first')).toBeInTheDocument();
            expect(optionCalls()).toHaveLength(0);
            expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();
        });
    });

    describe('an empty account list', () => {
        it('tells the user where to connect when creating connections is turned off', async () => {
            renderDialog({connectionCreationAllowed: false, workflowTemplateId: 'wf-slack-channel'});

            const row = await screen.findByTestId('connect-row-slack');

            expect(
                await within(row).findByText('No Slack accounts yet. Connect Slack from your integrations first.')
            ).toBeInTheDocument();
        });

        it('offers Connect instead of the hint when creating connections is allowed', async () => {
            renderDialog({workflowTemplateId: 'wf-slack-channel'});

            const row = await screen.findByTestId('connect-row-slack');

            expect(await within(row).findByRole('button', {name: 'Connect'})).toBeInTheDocument();
            expect(within(row).queryByText(/No Slack accounts yet/)).not.toBeInTheDocument();
        });

        it('shows no hint while the user has accounts', async () => {
            connections = [{componentName: 'slack', id: 9, name: 'Team Slack'}];

            renderDialog({connectionCreationAllowed: false, workflowTemplateId: 'wf-slack-channel'});

            const row = await screen.findByTestId('connect-row-slack');

            await within(row).findByRole('option', {name: 'Team Slack'});

            expect(within(row).queryByText(/No Slack accounts yet/)).not.toBeInTheDocument();
        });
    });
});

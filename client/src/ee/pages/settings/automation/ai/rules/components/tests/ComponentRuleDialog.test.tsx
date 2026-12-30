import ComponentRuleDialog from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog';
import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {ComponentRuleActionType, ComponentRulePhase} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {type ReactNode} from 'react';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
});

const {copilot, saveMutateMock, saveMutation} = vi.hoisted(() => ({
    copilot: {enabled: false},
    saveMutateMock: vi.fn(),
    saveMutation: {isPending: false},
}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open, source}: {open: boolean; source?: string}) =>
        open ? <div data-testid="copilot-panel">{source ?? 'no source'}</div> : null,
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: unknown) => unknown) => selector({ai: {copilot}}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useSaveComponentRuleMutation: () => ({isPending: saveMutation.isPending, mutate: saveMutateMock}),
    };
});

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {name: 'infobip', title: 'Infobip', version: 1},
            {name: 'salesforce', title: 'Salesforce', version: 1},
            {name: 'slack', title: 'Slack', version: 1},
            {name: 'twilio', title: 'Twilio', version: 1},
            {name: 'whatsApp', title: 'WhatsApp', version: 1},
        ],
    }),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    ComponentDefinitionKeys: {componentDefinition: () => ['componentDefinition']},
    useGetComponentDefinitionQuery: () => ({
        data: {
            actions: [{name: 'actionOnlyOperation', title: 'Action Only Operation'}],
            clusterElements: [{name: 'sendMessage', riskLevel: 'HIGH', title: 'Send Message', type: 'TOOLS'}],
            name: 'slack',
        },
    }),
}));

const {extraChannels} = vi.hoisted(() => ({extraChannels: {current: [] as object[]}}));

vi.mock('@/shared/queries/platform/clusterElementDefinitions.queries', () => ({
    useGetRootComponentClusterElementDefinitions: () => ({
        data: [
            ...extraChannels.current,
            {componentName: 'approvalTask', componentVersion: 1, name: 'approvalTask', title: 'Approval Task'},
            {componentName: 'chat', componentVersion: 1, name: 'chat', title: 'Chat Approval'},
            {componentName: 'discord', componentVersion: 1, name: 'approvalRequest', title: 'Discord Approval'},
            {componentName: 'slack', componentVersion: 1, name: 'approvalRequest', title: 'Slack Approval'},
        ],
    }),
}));

vi.mock('@/shared/components/component-config/ComponentConfigDialog', () => ({
    default: ({
        hideFromAi,
        initialValues,
        onSubmit,
        picker,
        target,
        title,
    }: {
        hideFromAi?: boolean;
        initialValues?: {parameters?: Record<string, unknown> | null};
        onSubmit: (values: {connectionId: string | null; parameters: Record<string, unknown>}) => void;
        picker?: ReactNode;
        target: {componentName: string} | null;
        title?: string;
    }) => (
        <div>
            {picker}

            <span>{`${title}, AI buttons ${hideFromAi ? 'hidden' : 'shown'}`}</span>

            <span>{`Configuring ${target?.componentName ?? 'nothing'} ${JSON.stringify(initialValues?.parameters ?? {})}`}</span>

            <button onClick={() => onSubmit({connectionId: '9', parameters: {channel: 'C-ADMINS'}})}>
                Submit channel
            </button>
        </div>
    ),
}));

const existingRule: ComponentRuleItemType = {
    approvalChannels: [],
    componentIcon: null,
    componentName: 'slack',
    componentTitle: 'Slack',
    condition: "contains(inputParameters['channel'], 'C05')",
    description: 'Flag messages to the incident channel',
    enabled: true,
    id: '3',
    phase: ComponentRulePhase.Before,
    ruleAction: ComponentRuleActionType.Tag,
    strict: false,
    toolName: 'sendMessage',
    toolRiskLevel: null,
    workspaceId: '1',
};

const approvalRule: ComponentRuleItemType = {
    ...existingRule,
    approvalChannels: [
        {
            clusterElementName: 'approvalRequest',
            componentName: 'discord',
            componentVersion: 1,
            connectionId: '4',
            parameters: {channelId: '7'},
        },
    ],
    ruleAction: ComponentRuleActionType.RequireApproval,
};

const organizationRule: ComponentRuleItemType = {...existingRule, id: '6', workspaceId: null};

const renderDialog = (componentRule?: ComponentRuleItemType, workspaceId: string | null = '1') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <ComponentRuleDialog
                componentRule={componentRule}
                onOpenChange={vi.fn()}
                open={true}
                workspaceId={workspaceId}
            />
        </QueryClientProvider>
    );

describe('ComponentRuleDialog', () => {
    beforeEach(() => {
        copilot.enabled = false;

        extraChannels.current = [];

        saveMutateMock.mockReset();

        saveMutation.isPending = false;
    });

    it('hides Generate with AI when the Copilot is disabled', () => {
        renderDialog(existingRule);

        expect(screen.queryByRole('button', {name: 'Generate with AI'})).not.toBeInTheDocument();
    });

    it('shows Generate with AI when the Copilot is enabled', () => {
        copilot.enabled = true;

        renderDialog(existingRule);

        expect(screen.getByRole('button', {name: 'Generate with AI'})).toBeEnabled();
    });

    it('opens the Copilot without the Build switch, so only Save persists the rule', async () => {
        copilot.enabled = true;

        renderDialog(existingRule);

        await userEvent.click(screen.getByRole('button', {name: 'Generate with AI'}));

        expect(screen.getByTestId('copilot-panel')).toHaveTextContent(Source.COMPONENT_RULE);
    });

    it('disables the Block option when the After phase is selected', async () => {
        renderDialog();

        expect(screen.getByRole('radio', {name: 'Block'})).toBeEnabled();

        await userEvent.click(screen.getByRole('radio', {name: 'After'}));

        expect(screen.getByRole('radio', {name: 'Block'})).toBeDisabled();
    });

    it('falls back to Tag when After is selected while Block was chosen', async () => {
        renderDialog();

        await userEvent.click(screen.getByRole('radio', {name: 'Block'}));
        await userEvent.click(screen.getByRole('radio', {name: 'After'}));

        expect(screen.getByRole('radio', {name: 'Tag'})).toBeChecked();
    });

    it('offers the component tools rather than its actions', async () => {
        renderDialog();

        await userEvent.click(screen.getByLabelText('Component'));
        await userEvent.click(screen.getByText('Slack'));
        await userEvent.click(screen.getByLabelText('Tool'));

        expect(screen.getByText('sendMessage')).toBeInTheDocument();
        expect(screen.queryByText('actionOnlyOperation')).not.toBeInTheDocument();
    });

    it('shows the risk level of each tool in the picker', async () => {
        renderDialog();

        await userEvent.click(screen.getByLabelText('Component'));
        await userEvent.click(screen.getByText('Slack'));
        await userEvent.click(screen.getByLabelText('Tool'));

        expect(screen.getByText('High')).toBeInTheDocument();
    });

    it('disables Require approval in the After phase', async () => {
        renderDialog();

        await userEvent.click(screen.getByLabelText('After'));

        expect(screen.getByLabelText('Require approval')).toBeDisabled();
        expect(screen.getByLabelText('Block')).toBeDisabled();
    });

    it('round-trips the fail closed checkbox', async () => {
        renderDialog();

        await userEvent.click(screen.getByLabelText('Fail closed'));

        expect(screen.getByLabelText('Fail closed')).toBeChecked();
        expect(screen.getByLabelText('Fire this rule when its condition cannot be evaluated')).toBeChecked();
    });

    it('prefills every field when editing an existing rule', () => {
        renderDialog(existingRule);

        expect(screen.getByLabelText('Condition')).toHaveValue("contains(inputParameters['channel'], 'C05')");
        expect(screen.getByLabelText('Description')).toHaveValue('Flag messages to the incident channel');
        expect(screen.getByRole('radio', {name: 'Before'})).toBeChecked();
        expect(screen.getByRole('radio', {name: 'Tag'})).toBeChecked();
    });

    it('submits the id when editing so the save updates in place', async () => {
        renderDialog(existingRule);

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(
            expect.objectContaining({
                componentName: 'slack',
                enabled: true,
                id: '3',
                phase: ComponentRulePhase.Before,
                ruleAction: ComponentRuleActionType.Tag,
                toolName: 'sendMessage',
            }),
            expect.anything()
        );
    });

    it('preserves the rule workspace when editing', async () => {
        renderDialog(existingRule);

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(expect.objectContaining({workspaceId: '1'}), expect.anything());
    });

    it('collapses newlines between tokens but keeps whitespace inside quoted values', async () => {
        renderDialog();

        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));
        await userEvent.click(screen.getByRole('option', {name: 'Slack'}));

        fireEvent.change(screen.getByLabelText('Condition'), {
            target: {
                value: "  inputParameters['name'] == 'a  b' ||\n  inputParameters[\"title\"] == \"it''s  x\" ||\n  contains(inputParameters['channel'],\n'C 05')\n",
            },
        });

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(
            expect.objectContaining({
                condition:
                    "inputParameters['name'] == 'a  b' || inputParameters[\"title\"] == \"it''s  x\" || contains(inputParameters['channel'], 'C 05')",
            }),
            expect.anything()
        );
    });

    it('disables Save while a save is pending', () => {
        saveMutation.isPending = true;

        renderDialog(existingRule);

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    it('submits without an id when adding', async () => {
        renderDialog();

        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));
        await userEvent.click(screen.getByRole('option', {name: 'Slack'}));
        await userEvent.type(screen.getByLabelText('Condition'), 'true');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(
            expect.objectContaining({componentName: 'slack', id: undefined, toolName: null}),
            expect.anything()
        );
    });

    it('keeps Save disabled until a component and a condition are supplied', async () => {
        renderDialog();

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));
        await userEvent.click(screen.getByRole('option', {name: 'Slack'}));

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        await userEvent.type(screen.getByLabelText('Condition'), 'true');

        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('resets the tool back to All tools when the component is changed', async () => {
        renderDialog();

        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));
        await userEvent.click(screen.getByRole('option', {name: 'Slack'}));

        await userEvent.click(screen.getByRole('combobox', {name: 'Tool'}));
        await userEvent.click(screen.getByRole('option', {name: /sendMessage/}));

        expect(screen.getByRole('combobox', {name: 'Tool'})).toHaveTextContent('sendMessage');

        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));
        await userEvent.click(screen.getByRole('option', {name: 'Salesforce'}));

        expect(screen.getByRole('combobox', {name: 'Tool'})).toHaveTextContent('All tools');
    });

    it('offers approval channels only for a rule that requires approval', async () => {
        renderDialog();

        expect(screen.queryByRole('button', {name: 'Add channel'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('radio', {name: 'Require approval'}));

        expect(screen.getByRole('button', {name: 'Add channel'})).toBeInTheDocument();
    });

    it('never offers the chat or the approval task channel', async () => {
        renderDialog(approvalRule);

        await userEvent.click(screen.getByRole('button', {name: 'Add channel'}));
        await userEvent.click(screen.getByRole('combobox', {name: 'Channel'}));

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
            'Discord Approval',
            'Slack Approval',
        ]);
    });

    it('saves an added channel next to the existing ones', async () => {
        renderDialog(approvalRule);

        await userEvent.click(screen.getByRole('button', {name: 'Add channel'}));
        await userEvent.click(screen.getByRole('combobox', {name: 'Channel'}));
        await userEvent.click(screen.getByRole('option', {name: 'Slack Approval'}));
        await userEvent.click(screen.getByRole('button', {name: 'Submit channel'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(
            expect.objectContaining({
                approvalChannels: [
                    ...approvalRule.approvalChannels,
                    {
                        clusterElementName: 'approvalRequest',
                        componentName: 'slack',
                        componentVersion: 1,
                        connectionId: '9',
                        parameters: {channel: 'C-ADMINS'},
                    },
                ],
            }),
            expect.anything()
        );
    });

    it('edits a channel with its stored values and removes it', async () => {
        renderDialog(approvalRule);

        await userEvent.click(screen.getByRole('button', {name: 'Edit Discord Approval channel'}));

        expect(screen.getByText('Configuring discord {"channelId":"7"}')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Submit channel'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenLastCalledWith(
            expect.objectContaining({
                approvalChannels: [
                    expect.objectContaining({
                        componentName: 'discord',
                        connectionId: '9',
                        parameters: {channel: 'C-ADMINS'},
                    }),
                ],
            }),
            expect.anything()
        );

        await userEvent.click(screen.getByRole('button', {name: 'Remove Discord Approval channel'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenLastCalledWith(
            expect.objectContaining({approvalChannels: []}),
            expect.anything()
        );
    });

    it('names the provider of channels that share a title', async () => {
        extraChannels.current = [
            {componentName: 'whatsApp', componentVersion: 1, name: 'whatsAppApprovalChannel', title: 'WhatsApp'},
            {componentName: 'twilio', componentVersion: 1, name: 'whatsAppApprovalChannel', title: 'WhatsApp'},
            {componentName: 'twilio', componentVersion: 1, name: 'smsApprovalChannel', title: 'SMS'},
            {componentName: 'infobip', componentVersion: 1, name: 'smsApprovalChannel', title: 'SMS'},
        ];

        renderDialog({
            ...approvalRule,
            approvalChannels: [
                {
                    clusterElementName: 'smsApprovalChannel',
                    componentName: 'twilio',
                    componentVersion: 1,
                    connectionId: '9',
                    parameters: {},
                },
            ],
        });

        expect(screen.getByRole('listitem', {name: 'Twilio (SMS)'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Edit Twilio (SMS) channel'}));

        expect(screen.getByText(/^Configure Twilio \(SMS\)/)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Submit channel'}));
        await userEvent.click(screen.getByRole('button', {name: 'Add channel'}));
        await userEvent.click(screen.getByRole('combobox', {name: 'Channel'}));

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
            'Discord Approval',
            'Infobip (SMS)',
            'Slack Approval',
            'Twilio (SMS)',
            'Twilio (WhatsApp)',
            'WhatsApp',
        ]);
    });

    it('offers no AI buttons for the properties of a channel', async () => {
        renderDialog(approvalRule);

        await userEvent.click(screen.getByRole('button', {name: 'Add channel'}));

        expect(screen.getByText('Add Approval Channel, AI buttons hidden')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Edit Discord Approval channel'}));

        expect(screen.getByText('Configure Discord Approval, AI buttons hidden')).toBeInTheDocument();
    });

    it('keeps the warning about who can approve in view', () => {
        renderDialog(approvalRule);

        expect(screen.getByText(/can approve, admin or not/)).toBeInTheDocument();
        expect(screen.queryByText(/listed under Approval Tasks/)).not.toBeInTheDocument();
    });

    it.each([
        ['Component', /whose tools this rule checks/],
        ['Tool', /how much damage one call can do/],
        ['Phase', /before the tool runs/],
        ['Enforcement', /refuses the call/],
        ['Approval channels', /listed under Approval Tasks/],
        ['Fail closed', /does not block your agents/],
        ['Description', /reason/],
        ['Condition', /equalsIgnoreCase and size/],
    ])('explains %s in a tooltip', async (label, explanation) => {
        renderDialog(approvalRule);

        fireEvent.focus(screen.getByRole('button', {name: `About ${label}`}));

        expect(await screen.findByRole('tooltip')).toHaveTextContent(explanation);
    });

    it('marks only the fields a rule cannot be saved without as required', () => {
        renderDialog();

        expect(screen.getByRole('combobox', {name: 'Component'})).toBeRequired();
        expect(screen.getByRole('textbox', {name: 'Condition'})).toBeRequired();
        expect(screen.getByRole('combobox', {name: 'Tool'})).not.toBeRequired();
        expect(screen.getByRole('textbox', {name: 'Description'})).not.toBeRequired();
        expect(screen.getAllByText('*')).toHaveLength(2);
    });

    it('drops the channels when the rule no longer requires approval', async () => {
        renderDialog(approvalRule);

        await userEvent.click(screen.getByRole('radio', {name: 'Block'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(expect.objectContaining({approvalChannels: []}), expect.anything());
    });

    it.each([
        ['1', /Applies to agents in this workspace only\.$/],
        [null, /Applies to every workspace in the organization\.$/],
    ])('saves a new rule at the level it is added from, workspace %s', async (workspaceId, scopeText) => {
        renderDialog(undefined, workspaceId);

        expect(screen.getByRole('dialog')).toHaveAccessibleDescription(scopeText);

        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));
        await userEvent.click(screen.getByRole('option', {name: 'Slack'}));
        await userEvent.type(screen.getByLabelText('Condition'), 'true');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(expect.objectContaining({workspaceId}), expect.anything());
    });

    it('keeps an organization rule at the organization level when editing it', async () => {
        renderDialog(organizationRule, null);

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(saveMutateMock).toHaveBeenCalledWith(
            expect.objectContaining({id: '6', workspaceId: null}),
            expect.anything()
        );
    });
});

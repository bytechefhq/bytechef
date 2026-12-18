import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import ToolApprovals from '../ToolApprovals';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
});

const hoisted = vi.hoisted(() => ({
    createRuleMutate: vi.fn(),
    defaultToolNames: ['deleteRecord', 'sendEmail'] as string[],
    deleteRuleMutate: vi.fn(),
    isTenantAdmin: true,
    rules: [] as {id: string; mode: string; toolName: string}[],
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.isTenantAdmin,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useAiHubToolApprovalDefaultToolNamesQuery: vi.fn(() => ({
            data: {aiHubToolApprovalDefaultToolNames: hoisted.defaultToolNames},
            isLoading: false,
        })),
        useAiHubToolApprovalRulesQuery: vi.fn(() => ({
            data: {aiHubToolApprovalRules: hoisted.rules},
            isLoading: false,
        })),
        useCreateAiHubToolApprovalRuleMutation: vi.fn(() => ({mutate: hoisted.createRuleMutate})),
        useDeleteAiHubToolApprovalRuleMutation: vi.fn(() => ({mutate: hoisted.deleteRuleMutate})),
    };
});

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {clusterElementsCount: {TOOLS: 1}, name: 'slack', title: 'Slack', version: 1},
            {clusterElementsCount: {}, name: 'logger', title: 'Logger', version: 1},
        ],
        isLoading: false,
    }),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: ({componentName}: {componentName: string}, enabled: boolean) => ({
        data:
            enabled && componentName === 'slack'
                ? {
                      clusterElements: [
                          {name: 'sendMessage', title: 'Send Message', type: 'TOOLS'},
                          {name: 'approvalChannel', title: 'Approval Channel', type: 'APPROVAL_CHANNELS'},
                      ],
                  }
                : undefined,
        isLoading: false,
    }),
}));

vi.mock(import('@tanstack/react-query'), async (importOriginal) => ({
    ...(await importOriginal()),
    useQueryClient: vi.fn(() => ({invalidateQueries: vi.fn()}) as never),
}));

const renderPage = () =>
    render(
        <MemoryRouter>
            <ToolApprovals />
        </MemoryRouter>
    );

const getApprovalSwitch = (toolName: string) => screen.getByRole('switch', {name: `Require approval for ${toolName}`});

describe('ToolApprovals', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.defaultToolNames = ['deleteRecord', 'sendEmail'];
        hoisted.isTenantAdmin = true;
        hoisted.rules = [
            {id: 'rule-1', mode: 'EXEMPT', toolName: 'sendEmail'},
            {id: 'rule-2', mode: 'REQUIRE', toolName: 'archiveChat'},
        ];

        useWorkspaceStore.setState({currentWorkspaceId: 7});
    });

    it('exempts a default tool when its approval is switched off', async () => {
        renderPage();

        const approvalSwitch = getApprovalSwitch('deleteRecord');

        expect(approvalSwitch).toBeChecked();

        await userEvent.click(approvalSwitch);

        expect(hoisted.createRuleMutate).toHaveBeenCalledWith({
            mode: 'EXEMPT',
            toolName: 'deleteRecord',
            workspaceId: '7',
        });
    });

    it('removes the exemption when the approval is switched back on', async () => {
        renderPage();

        const approvalSwitch = getApprovalSwitch('sendEmail');

        expect(approvalSwitch).not.toBeChecked();

        await userEvent.click(approvalSwitch);

        expect(hoisted.deleteRuleMutate).toHaveBeenCalledWith({ruleId: 'rule-1', workspaceId: '7'});
        expect(hoisted.createRuleMutate).not.toHaveBeenCalled();
    });

    it('keeps the rules of other tools on the Rules tab and deletes one', async () => {
        renderPage();

        expect(screen.queryByText('archiveChat')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Rules'}));

        expect(screen.getByText('archiveChat')).toBeInTheDocument();
        expect(screen.queryByText('sendEmail')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Delete the rule for archiveChat'}));

        expect(hoisted.deleteRuleMutate).toHaveBeenCalledWith({ruleId: 'rule-2', workspaceId: '7'});
    });

    it('adds a rule for a tool picked from a component', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('tab', {name: 'Rules'}));
        await userEvent.click(screen.getByRole('button', {name: 'Add rule'}));

        expect(screen.getByRole('combobox', {name: 'Tool'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));

        expect(screen.queryByRole('option', {name: 'Logger'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('option', {name: 'Slack'}));
        await userEvent.click(screen.getByRole('combobox', {name: 'Tool'}));

        expect(screen.queryByRole('option', {name: 'Approval Channel'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('option', {name: 'Send Message'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.createRuleMutate).toHaveBeenCalledWith(
            {mode: 'REQUIRE', toolName: 'slack_sendMessage', workspaceId: '7'},
            expect.anything()
        );
    });

    it('adds a rule for another tool but not for a built-in or an already ruled one', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('tab', {name: 'Rules'}));
        await userEvent.click(screen.getByRole('button', {name: 'Add rule'}));
        await userEvent.click(screen.getByRole('combobox', {name: 'Component'}));
        await userEvent.click(screen.getByRole('option', {name: 'Other tool'}));

        const toolNameInput = screen.getByLabelText('Tool name');

        await userEvent.type(toolNameInput, 'deleteRecord');

        expect(screen.getByRole('alert')).toHaveTextContent(/built in/);
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        await userEvent.clear(toolNameInput);
        await userEvent.type(toolNameInput, 'archiveChat');

        expect(screen.getByRole('alert')).toHaveTextContent(/already has a rule/);

        await userEvent.clear(toolNameInput);
        await userEvent.type(toolNameInput, 'createProject');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.createRuleMutate).toHaveBeenCalledWith(
            {mode: 'REQUIRE', toolName: 'createProject', workspaceId: '7'},
            expect.anything()
        );
    });

    it('shows the tools to a non-admin with disabled switches', () => {
        hoisted.isTenantAdmin = false;

        renderPage();

        expect(getApprovalSwitch('deleteRecord')).toBeDisabled();
        expect(getApprovalSwitch('sendEmail')).toBeDisabled();
    });
});

describe('ToolApprovals without rules', () => {
    beforeEach(() => {
        hoisted.rules = [];
    });

    it.each([
        {addRuleButtons: 1, isTenantAdmin: true},
        {addRuleButtons: 0, isTenantAdmin: false},
    ])('shows an empty card, admin: $isTenantAdmin', async ({addRuleButtons, isTenantAdmin}) => {
        hoisted.isTenantAdmin = isTenantAdmin;

        render(
            <MemoryRouter>
                <ToolApprovals />
            </MemoryRouter>
        );

        await userEvent.click(screen.getByRole('tab', {name: 'Rules'}));

        expect(screen.getByRole('heading', {name: 'No rules yet'})).toBeInTheDocument();
        expect(screen.queryByRole('table')).not.toBeInTheDocument();
        expect(screen.queryAllByRole('button', {name: 'Add rule'})).toHaveLength(addRuleButtons);
    });
});

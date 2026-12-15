import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {ComponentRuleActionType, ComponentRulePhase} from '@/shared/middleware/graphql';
import {render, resetAll, screen, within} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, test, vi} from 'vitest';

import ComponentRules2 from '../ComponentRules2';

const hoisted = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    observeMode: false,
    saveMutate: vi.fn(),
    saveSettingsSucceeds: true,
    updateSettingsMutate: vi.fn(),
    useComponentRulesQuery: vi.fn(),
}));

vi.mock('@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog', () => ({
    default: ({componentRule, open}: {componentRule?: {id: string}; open: boolean}) =>
        open ? <div data-testid="rule-dialog">{componentRule ? `edit ${componentRule.id}` : 'new'}</div> : null,
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useComponentRuleSettingsQuery: () => ({
            data: {
                componentRuleSettings: {
                    approvalExpiresInHours: 24,
                    inherited: false,
                    observeMode: hoisted.observeMode,
                },
            },
        }),
        useComponentRulesQuery: hoisted.useComponentRulesQuery,
        useDeleteComponentRuleMutation: () => ({isPending: false, mutate: hoisted.deleteMutate}),
        useResetComponentRuleSettingsMutation: () => ({isPending: false, mutate: vi.fn()}),
        useSaveComponentRuleMutation: () => ({mutate: hoisted.saveMutate}),
        useUpdateComponentRuleSettingsMutation: ({onSuccess}: {onSuccess: () => void}) => ({
            isPending: false,
            mutate: (variables: unknown) => {
                hoisted.updateSettingsMutate(variables);

                if (hoisted.saveSettingsSucceeds) {
                    onSuccess();
                }
            },
        }),
    };
});

const createComponentRule = (componentRule: Partial<ComponentRuleItemType>): ComponentRuleItemType => ({
    approvalChannels: [],
    componentIcon: null,
    componentName: 'slack',
    componentTitle: 'Slack',
    condition: "input['channel'] == 'general'",
    description: null,
    enabled: true,
    id: '1',
    phase: ComponentRulePhase.Before,
    ruleAction: ComponentRuleActionType.Tag,
    strict: false,
    toolName: null,
    toolRiskLevel: null,
    workspaceId: '1',
    ...componentRule,
});

const COMPONENT_RULES = [
    createComponentRule({id: '1'}),
    createComponentRule({
        componentName: 'googleMail',
        componentTitle: 'Gmail',
        condition: "input['to'] != 'team@example.com'",
        enabled: false,
        id: '2',
        ruleAction: ComponentRuleActionType.RequireApproval,
        strict: true,
        toolName: 'sendEmail',
        workspaceId: null,
    }),
    createComponentRule({
        componentName: 'salesforce',
        componentTitle: 'Salesforce',
        id: '3',
        ruleAction: ComponentRuleActionType.Block,
        toolName: 'deleteRecord',
    }),
];

const renderPage = (workspaceId: string | null = '1') =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <ComponentsTabToolbarProvider>
                    <ComponentsTabCountSlot />

                    <ComponentsTabToolbarSlot />

                    <ComponentRules2 workspaceId={workspaceId} />
                </ComponentsTabToolbarProvider>
            </MemoryRouter>
        </TooltipProvider>
    );

const getRows = () => within(screen.getByRole('list', {name: 'Agent rules'})).getAllByRole('listitem');

const getSwitchNames = () => screen.getAllByRole('switch').map((element) => element.getAttribute('aria-label'));

beforeEach(() => {
    vi.stubGlobal(
        'ResizeObserver',
        class {
            disconnect() {}
            observe() {}
            unobserve() {}
        }
    );

    hoisted.observeMode = false;
    hoisted.saveSettingsSucceeds = true;
    hoisted.useComponentRulesQuery.mockReturnValue({
        data: {componentRules: COMPONENT_RULES},
        error: null,
        isLoading: false,
    });
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('ComponentRules2', () => {
    test('shows a loading skeleton while the rules load', () => {
        hoisted.useComponentRulesQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderPage();

        expect(screen.queryByRole('button', {name: 'New Rule'})).not.toBeInTheDocument();
        expect(screen.getByLabelText('Loading agent rules')).toBeInTheDocument();
    });

    test('offers one New Rule button and the settings when there are no rules', async () => {
        hoisted.useComponentRulesQuery.mockReturnValue({data: {componentRules: []}, error: null, isLoading: false});

        renderPage();

        expect(screen.getByText('No Agent Rules')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Rule Settings'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'New Rule'}));

        expect(screen.getByTestId('rule-dialog')).toHaveTextContent('new');
    });

    test('lists the rules by name with their action, scope and fail closed mark', () => {
        renderPage();

        expect(screen.getByLabelText('3 agent rules')).toBeInTheDocument();
        expect(getSwitchNames()).toEqual([
            'Enable Gmail sendEmail rule',
            'Enable Salesforce deleteRecord rule',
            'Enable Slack All tools rule',
        ]);

        const gmailRow = within(getRows()[0]);

        expect(gmailRow.getByText('Require approval')).toBeInTheDocument();
        expect(gmailRow.getByText('Fail closed')).toBeInTheDocument();
        expect(gmailRow.getByText('All workspaces')).toBeInTheDocument();
        expect(within(getRows()[1]).getByText('This workspace')).toBeInTheDocument();
    });

    test('sorts by how strict the action is', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^action: sort/i}));

        expect(getSwitchNames()).toEqual([
            'Enable Salesforce deleteRecord rule',
            'Enable Gmail sendEmail rule',
            'Enable Slack All tools rule',
        ]);
    });

    test('finds a rule by its condition and filters the disabled ones', async () => {
        renderPage();

        const searchInput = screen.getByRole('searchbox', {name: 'Search agent rules'});

        await userEvent.type(searchInput, 'team@example.com');

        expect(getSwitchNames()).toEqual(['Enable Gmail sendEmail rule']);

        await userEvent.clear(searchInput);
        await userEvent.click(screen.getByRole('button', {name: /^filter and sort/i}));
        await userEvent.click(screen.getByRole('menuitemradio', {name: /^disabled/i}));

        expect(getSwitchNames()).toEqual(['Enable Gmail sendEmail rule']);
        expect(screen.getByLabelText('1 agent rule')).toBeInTheDocument();
    });

    test('opens the rule from its row and from the menu', async () => {
        renderPage();

        await userEvent.click(within(getRows()[1]).getByText('This workspace'));

        expect(screen.getByTestId('rule-dialog')).toHaveTextContent('edit 3');

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Slack All tools rule'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));

        expect(screen.getByTestId('rule-dialog')).toHaveTextContent('edit 1');
    });

    test('shows an organization rule as read-only in a workspace', async () => {
        renderPage();

        const gmailRow = within(getRows()[0]);

        expect(gmailRow.getByRole('switch')).toBeDisabled();
        expect(gmailRow.queryByRole('button', {name: /^more actions/i})).not.toBeInTheDocument();

        await userEvent.click(gmailRow.getByText('All workspaces'));

        expect(screen.queryByTestId('rule-dialog')).not.toBeInTheDocument();
    });

    test('lists only the organization rules at the organization level and enables one without opening it', async () => {
        renderPage(null);

        expect(getSwitchNames()).toEqual(['Enable Gmail sendEmail rule']);

        await userEvent.click(screen.getByRole('switch', {name: 'Enable Gmail sendEmail rule'}));

        expect(hoisted.saveMutate).toHaveBeenCalledWith(
            expect.objectContaining({enabled: true, id: '2', strict: true, workspaceId: null})
        );
        expect(screen.queryByTestId('rule-dialog')).not.toBeInTheDocument();
    });

    test('deletes a rule only after the confirmation', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Salesforce deleteRecord rule'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(hoisted.deleteMutate).not.toHaveBeenCalled();

        await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', {name: /delete|continue/i}));

        expect(hoisted.deleteMutate).toHaveBeenCalledWith({id: '3'});
        expect(screen.queryByTestId('rule-dialog')).not.toBeInTheDocument();
    });

    test.each([
        ['1', 'Observe mode', 'Approval expiry (hours)'],
        [null, 'Observe mode by default', 'Default approval expiry (hours)'],
    ])(
        'saves both settings together and closes the dialog for workspace %s',
        async (workspaceId, observeModeLabel, approvalExpiryLabel) => {
            renderPage(workspaceId);

            await userEvent.click(screen.getByRole('button', {name: 'Rule Settings'}));

            expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

            await userEvent.click(screen.getByRole('switch', {name: observeModeLabel}));
            await userEvent.clear(screen.getByLabelText(approvalExpiryLabel));
            await userEvent.type(screen.getByLabelText(approvalExpiryLabel), '48');

            expect(hoisted.updateSettingsMutate).not.toHaveBeenCalled();

            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            expect(hoisted.updateSettingsMutate).toHaveBeenCalledTimes(1);
            expect(hoisted.updateSettingsMutate).toHaveBeenCalledWith({
                approvalExpiresInHours: 48,
                observeMode: true,
                workspaceId,
            });
            expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        }
    );

    test('drops the changed settings on Cancel', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Rule Settings'}));
        await userEvent.click(screen.getByRole('switch', {name: 'Observe mode'}));
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(hoisted.updateSettingsMutate).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Rule Settings'}));

        expect(screen.getByRole('switch', {name: 'Observe mode'})).not.toBeChecked();
    });

    test('keeps the dialog and the changed settings open when saving fails', async () => {
        hoisted.saveSettingsSucceeds = false;

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Rule Settings'}));
        await userEvent.click(screen.getByRole('switch', {name: 'Observe mode'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.updateSettingsMutate).toHaveBeenCalledTimes(1);
        expect(screen.getByRole('switch', {name: 'Observe mode'})).toBeChecked();
    });

    test('says when observe mode is on, also without any rule', () => {
        hoisted.observeMode = true;
        hoisted.useComponentRulesQuery.mockReturnValue({data: {componentRules: []}, error: null, isLoading: false});

        renderPage();

        expect(screen.getByText(/observe mode is on/i)).toBeInTheDocument();
        expect(screen.getByText('No Agent Rules')).toBeInTheDocument();
    });
});

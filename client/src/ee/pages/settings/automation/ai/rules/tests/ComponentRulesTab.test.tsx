import ComponentRulesTab from '@/ee/pages/settings/automation/ai/rules/ComponentRulesTab';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {
    componentRuleSettingsMock,
    resetComponentRuleSettingsMutateMock,
    tenantComponentRuleSettingsMock,
    updateComponentRuleSettingsMutateMock,
    useComponentRulesQueryMock,
} = vi.hoisted(() => ({
    componentRuleSettingsMock: {
        current: {approvalExpiresInHours: 24, inherited: false, observeMode: false},
    },
    resetComponentRuleSettingsMutateMock: vi.fn(),
    tenantComponentRuleSettingsMock: {
        current: {approvalExpiresInHours: 1440, inherited: false, observeMode: false},
    },
    updateComponentRuleSettingsMutateMock: vi.fn(),
    useComponentRulesQueryMock: vi.fn(() => ({data: {componentRules: []}, error: undefined, isLoading: false})),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useComponentRuleSettingsQuery: (variables: {workspaceId?: string | null}) => ({
            data: {
                componentRuleSettings:
                    variables.workspaceId == null
                        ? tenantComponentRuleSettingsMock.current
                        : componentRuleSettingsMock.current,
            },
        }),
        useComponentRulesQuery: useComponentRulesQueryMock,
        useResetComponentRuleSettingsMutation: () => ({
            isPending: false,
            mutate: resetComponentRuleSettingsMutateMock,
        }),
        useUpdateComponentRuleSettingsMutation: () => ({mutate: updateComponentRuleSettingsMutateMock}),
    };
});

const renderTab = (workspaceId: string | null = '1') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <MemoryRouter>
                <ComponentRulesTab workspaceId={workspaceId} />
            </MemoryRouter>
        </QueryClientProvider>
    );

const renderTabWithSettings = ({inherited, observeMode}: {inherited: boolean; observeMode: boolean}) => {
    componentRuleSettingsMock.current = {approvalExpiresInHours: 24, inherited, observeMode};

    return renderTab();
};

describe('ComponentRulesTab', () => {
    beforeEach(() => {
        componentRuleSettingsMock.current = {approvalExpiresInHours: 24, inherited: false, observeMode: false};
        tenantComponentRuleSettingsMock.current = {approvalExpiresInHours: 1440, inherited: false, observeMode: false};
        resetComponentRuleSettingsMutateMock.mockReset();
        updateComponentRuleSettingsMutateMock.mockReset();
        useComponentRulesQueryMock.mockClear();
    });

    it('saves the observe mode only once Save is pressed', async () => {
        renderTab();

        await userEvent.click(screen.getByRole('switch', {name: 'Observe mode'}));

        expect(updateComponentRuleSettingsMutateMock).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(updateComponentRuleSettingsMutateMock).toHaveBeenCalledWith({
            approvalExpiresInHours: 24,
            observeMode: true,
            workspaceId: '1',
        });
    });

    it('does not render the observe mode banner when observe mode is off', () => {
        renderTab();

        expect(screen.queryByText(/Observe mode is on/)).not.toBeInTheDocument();
    });

    it('renders the observe mode banner while observe mode is on', () => {
        componentRuleSettingsMock.current = {approvalExpiresInHours: 24, inherited: false, observeMode: true};

        renderTab();

        expect(screen.getByText(/Observe mode is on/)).toBeInTheDocument();
    });

    it('passes the given workspace to the rules query', async () => {
        renderTab();

        await waitFor(() => {
            expect(useComponentRulesQueryMock).toHaveBeenCalledWith(expect.objectContaining({workspaceId: '1'}));
        });
    });

    it('labels an inherited settings value as inherited', () => {
        renderTabWithSettings({inherited: true, observeMode: false});

        expect(screen.getByText(/inherited from the organization default/i)).toBeInTheDocument();
    });

    it('does not label a settings value as inherited when the workspace has its own override', () => {
        renderTabWithSettings({inherited: false, observeMode: true});

        expect(screen.queryByText(/inherited from the organization default/i)).not.toBeInTheDocument();
    });

    it('does not label an override as inherited even when its value equals what the organization default happens to be', () => {
        renderTabWithSettings({inherited: false, observeMode: false});

        expect(screen.queryByText(/inherited from the organization default/i)).not.toBeInTheDocument();
    });

    it('saves the organization observe mode with a null workspace', async () => {
        renderTab(null);

        await userEvent.click(screen.getByRole('switch', {name: 'Observe mode by default'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(updateComponentRuleSettingsMutateMock).toHaveBeenCalledWith({
            approvalExpiresInHours: 1440,
            observeMode: true,
            workspaceId: null,
        });
    });

    it('saves a changed workspace approval expiry', async () => {
        renderTab();

        const approvalExpiryInput = screen.getByLabelText('Approval expiry (hours)');

        await userEvent.clear(approvalExpiryInput);
        await userEvent.type(approvalExpiryInput, '48');

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(updateComponentRuleSettingsMutateMock).toHaveBeenCalledWith({
            approvalExpiresInHours: 48,
            observeMode: false,
            workspaceId: '1',
        });
    });

    it('saves a changed organization default approval expiry', async () => {
        renderTab(null);

        const approvalExpiryInput = screen.getByLabelText('Default approval expiry (hours)');

        await userEvent.clear(approvalExpiryInput);
        await userEvent.type(approvalExpiryInput, '72');

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(updateComponentRuleSettingsMutateMock).toHaveBeenCalledWith({
            approvalExpiresInHours: 72,
            observeMode: false,
            workspaceId: null,
        });
    });

    it.each(['0', '2161'])('rejects an approval expiry of %s hours', async (approvalExpiresInHours) => {
        renderTab();

        const approvalExpiryInput = screen.getByLabelText('Approval expiry (hours)');

        await userEvent.clear(approvalExpiryInput);
        await userEvent.type(approvalExpiryInput, approvalExpiresInHours);

        expect(screen.getByText(/between 1 and 2160/)).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    it('keeps Cancel and Save disabled while nothing is changed', () => {
        renderTab();

        expect(screen.getByRole('button', {name: 'Cancel'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    it('puts the saved values back on Cancel', async () => {
        renderTab();

        const approvalExpiryInput = screen.getByLabelText('Approval expiry (hours)');

        await userEvent.clear(approvalExpiryInput);
        await userEvent.type(approvalExpiryInput, '48');
        await userEvent.click(screen.getByRole('switch', {name: 'Observe mode'}));
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(approvalExpiryInput).toHaveValue(24);
        expect(screen.getByRole('switch', {name: 'Observe mode'})).not.toBeChecked();
        expect(updateComponentRuleSettingsMutateMock).not.toHaveBeenCalled();
    });

    it('resets a workspace override to the organization default', async () => {
        renderTabWithSettings({inherited: false, observeMode: true});

        await userEvent.click(screen.getByRole('button', {name: 'Reset to organization default'}));

        expect(resetComponentRuleSettingsMutateMock).toHaveBeenCalledWith({workspaceId: '1'});
    });

    it('offers no reset while the workspace inherits the organization default', () => {
        renderTabWithSettings({inherited: true, observeMode: false});

        expect(screen.queryByRole('button', {name: 'Reset to organization default'})).not.toBeInTheDocument();
    });

    it('shows only the settings of its own level', () => {
        const {unmount} = renderTab();

        expect(screen.getByRole('group', {name: 'Workspace settings'})).toBeInTheDocument();
        expect(screen.queryByRole('group', {name: 'Organization default'})).not.toBeInTheDocument();

        unmount();

        renderTab(null);

        expect(screen.getByRole('group', {name: 'Organization default'})).toBeInTheDocument();
        expect(screen.queryByRole('group', {name: 'Workspace settings'})).not.toBeInTheDocument();
    });
});

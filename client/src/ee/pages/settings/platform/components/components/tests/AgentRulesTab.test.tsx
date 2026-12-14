import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {render, resetAll, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {type ReactNode} from 'react';
import {afterEach, beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import AgentRulesTab from '../AgentRulesTab';

const hoisted = vi.hoisted(() => ({
    isFeatureFlagEnabled: vi.fn(),
    useGetWorkspacesQuery: vi.fn(),
}));

vi.mock('@/ee/pages/settings/automation/ai/rules/ComponentRulesTab', () => ({
    default: ({workspaceId}: {workspaceId?: string}) => <div data-testid="rules">{workspaceId}</div>,
}));

vi.mock('@/ee/pages/settings/automation/ai/rules2/ComponentRules2', () => ({
    default: ({workspaceId, workspaceSelect}: {workspaceId?: string; workspaceSelect?: ReactNode}) => (
        <div>
            {workspaceSelect}

            <div data-testid="rules2">{workspaceId}</div>
        </div>
    ),
}));

vi.mock('@/ee/shared/queries/automation/workspaces.queries', () => ({
    useGetWorkspacesQuery: hoisted.useGetWorkspacesQuery,
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => hoisted.isFeatureFlagEnabled,
}));

const WORKSPACES = [
    {id: 1, name: 'Default'},
    {id: 2, name: 'Marketing'},
];

beforeAll(() => {
    window.HTMLElement.prototype.hasPointerCapture = vi.fn();
    window.HTMLElement.prototype.scrollIntoView = vi.fn();
});

beforeEach(() => {
    useWorkspaceStore.setState({currentWorkspaceId: 2});

    hoisted.isFeatureFlagEnabled.mockReturnValue(true);
    hoisted.useGetWorkspacesQuery.mockReturnValue({data: WORKSPACES, error: null, isLoading: false});
});

afterEach(() => {
    resetAll();
});

describe('AgentRulesTab', () => {
    it('starts with the current workspace', () => {
        render(<AgentRulesTab />);

        expect(screen.getByTestId('rules2')).toHaveTextContent('2');
        expect(screen.getByRole('combobox', {name: 'Workspace'})).toHaveTextContent('Marketing');
    });

    it('falls back to the first workspace when the current one does not exist', () => {
        useWorkspaceStore.setState({currentWorkspaceId: 99});

        render(<AgentRulesTab />);

        expect(screen.getByTestId('rules2')).toHaveTextContent('1');
    });

    it('shows the rules of the picked workspace without changing the current workspace', async () => {
        render(<AgentRulesTab />);

        await userEvent.click(screen.getByRole('combobox', {name: 'Workspace'}));
        await userEvent.click(screen.getByRole('option', {name: 'Default'}));

        expect(screen.getByTestId('rules2')).toHaveTextContent('1');
        expect(useWorkspaceStore.getState().currentWorkspaceId).toBe(2);
    });

    it('shows no workspace picker when there is one workspace', () => {
        hoisted.useGetWorkspacesQuery.mockReturnValue({data: [WORKSPACES[0]], error: null, isLoading: false});

        render(<AgentRulesTab />);

        expect(screen.getByTestId('rules2')).toHaveTextContent('1');
        expect(screen.queryByRole('combobox', {name: 'Workspace'})).not.toBeInTheDocument();
    });

    it('shows the existing list with the picker while the redesign flag is off', () => {
        hoisted.isFeatureFlagEnabled.mockReturnValue(false);

        render(<AgentRulesTab />);

        expect(screen.getByTestId('rules')).toHaveTextContent('2');
        expect(screen.queryByTestId('rules2')).not.toBeInTheDocument();
        expect(screen.getByRole('combobox', {name: 'Workspace'})).toBeInTheDocument();
    });
});

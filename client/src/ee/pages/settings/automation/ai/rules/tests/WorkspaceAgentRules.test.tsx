import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {render, resetAll, screen} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import WorkspaceAgentRules from '../WorkspaceAgentRules';

const hoisted = vi.hoisted(() => ({isFeatureFlagEnabled: vi.fn()}));

vi.mock('@/ee/pages/settings/automation/ai/rules/ComponentRulesTab', () => ({
    default: ({workspaceId}: {workspaceId: string | null}) => <div data-testid="rules">{workspaceId}</div>,
}));

vi.mock('@/ee/pages/settings/automation/ai/rules2/ComponentRules2', () => ({
    default: ({workspaceId}: {workspaceId: string | null}) => <div data-testid="rules2">{workspaceId}</div>,
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => hoisted.isFeatureFlagEnabled,
}));

beforeEach(() => {
    useWorkspaceStore.setState({currentWorkspaceId: 2});
});

afterEach(() => {
    resetAll();
});

describe('WorkspaceAgentRules', () => {
    it.each([
        [true, 'rules2'],
        [false, 'rules'],
    ])('shows the rules of the current workspace while the redesign flag is %s', (redesignEnabled, testId) => {
        hoisted.isFeatureFlagEnabled.mockReturnValue(redesignEnabled);

        render(<WorkspaceAgentRules />);

        expect(screen.getByTestId(testId)).toHaveTextContent('2');
    });

    it('never falls back to the organization rules while the workspace is unknown', () => {
        hoisted.isFeatureFlagEnabled.mockReturnValue(true);
        useWorkspaceStore.setState({currentWorkspaceId: undefined});

        render(<WorkspaceAgentRules />);

        expect(screen.queryByTestId('rules2')).not.toBeInTheDocument();
    });
});

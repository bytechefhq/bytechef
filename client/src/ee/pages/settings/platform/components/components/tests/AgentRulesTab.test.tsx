import {render, resetAll, screen} from '@/shared/util/test-utils';
import {afterEach, describe, expect, it, vi} from 'vitest';

import AgentRulesTab from '../AgentRulesTab';

const hoisted = vi.hoisted(() => ({isFeatureFlagEnabled: vi.fn()}));

vi.mock('@/ee/pages/settings/automation/ai/rules/ComponentRulesTab', () => ({
    default: ({workspaceId}: {workspaceId: string | null}) => <div data-testid="rules">{String(workspaceId)}</div>,
}));

vi.mock('@/ee/pages/settings/automation/ai/rules2/ComponentRules2', () => ({
    default: ({workspaceId}: {workspaceId: string | null}) => <div data-testid="rules2">{String(workspaceId)}</div>,
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => hoisted.isFeatureFlagEnabled,
}));

afterEach(() => {
    resetAll();
});

describe('AgentRulesTab', () => {
    it.each([
        [true, 'rules2'],
        [false, 'rules'],
    ])('shows the organization rules while the redesign flag is %s', (redesignEnabled, testId) => {
        hoisted.isFeatureFlagEnabled.mockReturnValue(redesignEnabled);

        render(<AgentRulesTab />);

        expect(screen.getByTestId(testId)).toHaveTextContent('null');
    });
});

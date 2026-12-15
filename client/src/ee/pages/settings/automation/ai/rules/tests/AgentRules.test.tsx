import {render, screen} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import AgentRules from '../AgentRules';

vi.mock('@/ee/pages/settings/automation/ai/rules/AgentRulesPanel', () => ({
    default: ({level}: {level: string}) => <div data-testid="rules">{level}</div>,
}));

describe('AgentRules', () => {
    it('shows the organization rules on the Agent Rules tab of the Agents page', () => {
        render(<AgentRules />);

        expect(screen.getByText('Agents')).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: /Agent Rules/})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('rules')).toHaveTextContent('organization');
    });
});

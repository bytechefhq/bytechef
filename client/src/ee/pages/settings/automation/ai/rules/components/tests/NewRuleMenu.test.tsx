import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, resetAll, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type AgentRulesLevelType} from '../../utils/agentRulesLevel';
import NewRuleMenu from '../NewRuleMenu';

const onWriteRuleClick = vi.fn();

const CurrentPath = () => <div data-testid="path">{useLocation().pathname}</div>;

const renderMenu = (level: AgentRulesLevelType = 'workspace') =>
    render(
        <MemoryRouter>
            <NewRuleMenu level={level} onWriteRuleClick={onWriteRuleClick} />

            <CurrentPath />
        </MemoryRouter>
    );

const setCopilotEnabled = (enabled: boolean) => {
    applicationInfoStore.setState((state) => ({
        ai: {...state.ai, copilot: {...state.ai.copilot, enabled}},
    }));
};

describe('NewRuleMenu', () => {
    beforeEach(() => {
        onWriteRuleClick.mockClear();

        setCopilotEnabled(true);
    });

    afterEach(() => {
        setCopilotEnabled(false);
        resetAll();
    });

    it('opens the rule form directly when Copilot is disabled', async () => {
        setCopilotEnabled(false);

        renderMenu();

        await userEvent.click(screen.getByRole('button', {name: 'New Rule'}));

        expect(onWriteRuleClick).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('menuitem')).not.toBeInTheDocument();
    });

    it('still offers the rule form when Copilot is enabled', async () => {
        renderMenu();

        await userEvent.click(screen.getByRole('button', {name: 'New Rule'}));
        await userEvent.click(screen.getByRole('menuitem', {name: /write rule/i}));

        expect(onWriteRuleClick).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['organization' as const, '/settings/ai/agents/rules/new'],
        ['workspace' as const, '/automation/settings/ai/agents/rules/new'],
    ])('opens the composer of the %s level', async (level, path) => {
        renderMenu(level);

        await userEvent.click(screen.getByRole('button', {name: 'New Rule'}));
        await userEvent.click(screen.getByRole('menuitem', {name: /create with ai/i}));

        expect(screen.getByTestId('path')).toHaveTextContent(path);
    });
});

import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Agents from '../Agents';

const hoisted = vi.hoisted(() => ({redesignEnabled: true, tenantAdmin: true}));

vi.mock('@/ee/pages/settings/automation/ai/guardrails/GuardrailsPanel', () => ({
    default: () => <div data-testid="guardrails" />,
}));

vi.mock('@/ee/pages/settings/automation/ai/rules/AgentRulesPanel', () => ({
    default: ({level}: {level: string}) => <div data-testid="rules">{level}</div>,
}));

vi.mock('@/ee/pages/settings/automation/ai/system-prompt/SystemPromptPanel', () => ({
    default: () => <div data-testid="system-prompt" />,
}));

vi.mock('@/pages/automation/ai/memories/Memories', () => ({
    default: ({tabbed}: {tabbed?: boolean}) => <div data-testid="memories">{String(!!tabbed)}</div>,
}));

vi.mock('@/pages/automation/ai/memories2/Memories2', () => ({
    default: ({owner, tabbed}: {owner?: string; tabbed?: boolean}) => (
        <div data-owner={owner} data-testid="memories2">
            {String(!!tabbed)}
        </div>
    ),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => () => hoisted.redesignEnabled,
}));

const setEdition = (edition: EditionType) => applicationInfoStore.setState({application: {edition}});

const renderPage = () =>
    render(
        <MemoryRouter initialEntries={['/automation/settings/ai/agents/memories']}>
            <Routes>
                <Route element={<Agents tab="memories" />} path="/automation/settings/ai/agents/memories" />

                <Route element={<Agents tab="rules" />} path="/automation/settings/ai/agents/rules" />

                <Route element={<Agents tab="system-prompt" />} path="/automation/settings/ai/agents/system-prompt" />

                <Route element={<Agents tab="guardrails" />} path="/automation/settings/ai/agents/guardrails" />
            </Routes>
        </MemoryRouter>
    );

beforeEach(() => {
    hoisted.redesignEnabled = true;
    hoisted.tenantAdmin = true;

    setEdition(EditionType.EE);
});

describe('Agents', () => {
    it('opens the workspace rules from the Agent Rules tab', async () => {
        renderPage();

        expect(screen.getByRole('tab', {name: 'Memories'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('memories2')).toHaveTextContent('true');

        await userEvent.click(screen.getByRole('tab', {name: /Agent Rules/}));

        expect(screen.getByRole('tab', {name: /Agent Rules/})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('rules')).toHaveTextContent('workspace');
    });

    it('opens the system prompt from its tab', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('tab', {name: 'System Prompt'}));

        expect(screen.getByRole('tab', {name: 'System Prompt'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('system-prompt')).toBeInTheDocument();
    });

    it('opens the guardrails from their tab', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('tab', {name: 'Guardrails'}));

        expect(screen.getByRole('tab', {name: 'Guardrails'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('guardrails')).toBeInTheDocument();
    });

    it('marks the whole page as Beta instead of the Agent Rules tab', () => {
        renderPage();

        expect(within(screen.getByRole('banner')).getByText('Beta')).toBeInTheDocument();
        expect(within(screen.getByRole('tablist')).queryByText('Beta')).not.toBeInTheDocument();
    });

    it('shows the original Memories list while the redesign flag is off', () => {
        hoisted.redesignEnabled = false;

        renderPage();

        expect(screen.getByTestId('memories')).toHaveTextContent('true');
    });

    it.each([
        ['leaves out the memories the AI Hub assistant stores', EditionType.EE, true, 'deployments'],
        ['lists every memory while AI Hub is off', EditionType.EE, false, 'all'],
        ['lists every memory in the Community edition', EditionType.CE, true, 'all'],
    ])('%s', (_, edition, aiHubEnabled, owner) => {
        const {ai} = applicationInfoStore.getState();

        applicationInfoStore.setState({ai: {...ai, hub: {...ai.hub, enabled: aiHubEnabled}}});

        setEdition(edition);

        renderPage();

        expect(screen.getByTestId('memories2')).toHaveAttribute('data-owner', owner);
    });

    it.each([
        ['a non-admin', EditionType.EE, false],
        ['the Community edition', EditionType.CE, true],
    ])('shows only the Memories page to %s', (_, edition, tenantAdmin) => {
        hoisted.tenantAdmin = tenantAdmin;

        setEdition(edition);

        renderPage();

        expect(screen.queryByRole('tab')).not.toBeInTheDocument();
        expect(screen.getByTestId('memories2')).toHaveTextContent('false');
    });
});

import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import OrganizationAgents from '../OrganizationAgents';
import OrganizationAgentsIndexRedirect from '../OrganizationAgentsIndexRedirect';

const hoisted = vi.hoisted(() => ({tenantAdmin: true}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

vi.mock('@/ee/pages/settings/automation/ai/rules/AgentRulesPanel', () => ({
    default: ({level}: {level: string}) => <div data-testid="rules">{level}</div>,
}));

vi.mock('@/pages/automation/ai/building-rules/BuildingRules', () => ({
    default: () => <div data-testid="building-rules" />,
}));

const setEdition = (edition: EditionType) => applicationInfoStore.setState({application: {edition}});

const renderPage = () =>
    render(
        <MemoryRouter initialEntries={['/settings/ai/agents']}>
            <Routes>
                <Route element={<OrganizationAgentsIndexRedirect />} path="/settings/ai/agents" />

                <Route element={<OrganizationAgents tab="rules" />} path="/settings/ai/agents/rules" />

                <Route
                    element={<OrganizationAgents tab="building-rules" />}
                    path="/settings/ai/agents/building-rules"
                />
            </Routes>
        </MemoryRouter>
    );

beforeEach(() => {
    hoisted.tenantAdmin = true;

    setEdition(EditionType.EE);
});

describe('OrganizationAgents', () => {
    it('opens on the organization rules for agents and lists Building Rules after them', async () => {
        renderPage();

        expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Agent Rules', 'Building Rules']);
        expect(screen.getByTestId('rules')).toHaveTextContent('organization');

        await userEvent.click(screen.getByRole('tab', {name: 'Building Rules'}));

        expect(screen.getByRole('tab', {name: 'Building Rules'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('building-rules')).toBeInTheDocument();
    });

    it.each([
        ['the Community edition', EditionType.CE, true],
        ['a member', EditionType.EE, false],
    ])('opens on Building Rules, the only tab, for %s', (_, edition, tenantAdmin) => {
        hoisted.tenantAdmin = tenantAdmin;

        setEdition(edition);

        renderPage();

        expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Building Rules']);
        expect(screen.getByTestId('building-rules')).toBeInTheDocument();
    });

    it('marks the whole page as Beta', () => {
        renderPage();

        expect(within(screen.getByRole('banner')).getByText('Beta')).toBeInTheDocument();
    });
});

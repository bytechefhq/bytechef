import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, expect, it, vi} from 'vitest';

import AiHubSettings from '../AiHubSettings';

const hoisted = vi.hoisted(() => ({isTenantAdmin: true}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.isTenantAdmin,
}));

vi.mock('@/pages/automation/ai/memories/Memories', () => ({
    default: ({owner}: {owner?: string}) => <div>{`memories of ${owner}`}</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/settings/ToolApprovals', () => ({
    default: () => <div>tool approvals content</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/settings/Tools', () => ({
    default: () => <div>tools content</div>,
}));

const renderSettings = (path: string) =>
    render(
        <MemoryRouter initialEntries={[`/automation/settings/ai/hub/${path}`]}>
            <Routes>
                <Route element={<AiHubSettings tab="memories" />} path="/automation/settings/ai/hub/memories" />

                <Route
                    element={<AiHubSettings tab="tool-approvals" />}
                    path="/automation/settings/ai/hub/tool-approvals"
                />

                <Route element={<AiHubSettings tab="tools" />} path="/automation/settings/ai/hub/tools" />
            </Routes>
        </MemoryRouter>
    );

beforeEach(() => {
    hoisted.isTenantAdmin = true;
});

it('titles the page AI Hub with a Beta badge and splits it into tabs', () => {
    renderSettings('memories');

    expect(screen.getByText('AI Hub')).toBeInTheDocument();
    expect(screen.getByText('Beta')).toBeInTheDocument();
    expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Memories', 'Tools', 'Tool Approvals']);
});

it('shows one tab at a time', async () => {
    const user = userEvent.setup();

    renderSettings('memories');

    expect(screen.getByText('memories of user')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', {name: 'Tool Approvals'}));

    expect(screen.getByText('tool approvals content')).toBeInTheDocument();
    expect(screen.queryByText('memories of user')).not.toBeInTheDocument();

    await user.click(screen.getByRole('tab', {name: 'Tools'}));

    expect(screen.getByText('tools content')).toBeInTheDocument();
});

it('tells users who are not admins that only admins change approvals', () => {
    hoisted.isTenantAdmin = false;

    renderSettings('tool-approvals');

    expect(screen.getByText(/Only admins can change this/)).toBeInTheDocument();
});

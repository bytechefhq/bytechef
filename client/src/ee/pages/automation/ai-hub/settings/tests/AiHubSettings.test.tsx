import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {expect, it, vi} from 'vitest';

import AiHubSettings from '../AiHubSettings';

vi.mock('@/pages/automation/ai/memories/Memories', () => ({
    default: ({owner}: {owner?: string}) => <div data-testid="memories">{owner}</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/settings/ToolApprovals', () => ({
    default: () => <section aria-label="Tool Approvals" />,
}));

it(`titles the page AI Hub with a Beta badge and shows the Tool Approvals and the user's Memories sections`, () => {
    render(
        <MemoryRouter>
            <AiHubSettings />
        </MemoryRouter>
    );

    expect(screen.getByText('AI Hub')).toBeInTheDocument();
    expect(screen.getByText('Beta')).toBeInTheDocument();
    expect(screen.getByRole('region', {name: 'Tool Approvals'})).toBeInTheDocument();
    expect(screen.getByRole('region', {name: 'Memories'})).toBeInTheDocument();
    expect(screen.getByTestId('memories')).toHaveTextContent('user');
});

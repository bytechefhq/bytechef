import {render, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it} from 'vitest';

import SettingsNavGroup from '../SettingsNavGroup';

const items = [{href: '/settings/ai/agents', title: 'Agents'}];

const getGroup = (currentHref: string) => (
    <MemoryRouter>
        <SettingsNavGroup isCurrent={(href) => href === currentHref} items={items} title="AI" />
    </MemoryRouter>
);

describe('SettingsNavGroup', () => {
    it('opens when one of its items becomes the current page', () => {
        const {rerender} = render(getGroup('/settings/api-keys'));

        expect(screen.queryByText('Agents')).not.toBeInTheDocument();

        rerender(getGroup('/settings/ai/agents'));

        expect(screen.getByText('Agents')).toBeInTheDocument();
    });

    it('can be closed while it holds the current page', async () => {
        render(getGroup('/settings/ai/agents'));

        await userEvent.click(screen.getByRole('button', {name: 'AI'}));

        expect(screen.queryByText('Agents')).not.toBeInTheDocument();
    });
});

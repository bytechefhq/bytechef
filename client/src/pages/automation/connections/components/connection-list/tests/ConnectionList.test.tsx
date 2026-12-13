import {Connection} from '@/shared/middleware/automation/configuration';
import {render, screen} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ConnectionList from '../ConnectionList';

vi.mock('../ConnectionListItem', () => ({
    default: ({arrived, connection}: {arrived: boolean; connection: Connection}) => (
        <li data-arrived={String(arrived)}>{connection.name}</li>
    ),
}));

const CONNECTIONS = [
    {componentName: 'slack', id: 7, name: 'My Slack'},
    {componentName: 'gmail', id: 8, name: 'My Gmail'},
    {componentName: 'gmail', name: 'Unsaved Gmail'},
] as Connection[];

describe('ConnectionList', () => {
    it('marks only the connection that arrived from the Command Bar', () => {
        render(
            <ConnectionList arrivedConnectionId="8" componentDefinitions={[]} connections={CONNECTIONS} tags={[]} />
        );

        expect(screen.getByText('My Gmail')).toHaveAttribute('data-arrived', 'true');
        expect(screen.getByText('My Slack')).toHaveAttribute('data-arrived', 'false');
        expect(screen.getByText('Unsaved Gmail')).toHaveAttribute('data-arrived', 'false');
    });
});

import {render, screen} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppVersionsTab from '../AppVersionsTab';

const hoisted = vi.hoisted(() => ({
    appVersions: [] as Array<Record<string, unknown>>,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppVersionsQuery: vi.fn(() => ({data: {appVersions: hoisted.appVersions}, error: null, isLoading: false})),
}));

const {useAppVersionsQuery} = await import('@/shared/middleware/graphql');

describe('AppVersionsTab', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.appVersions = [
            {
                appId: '5',
                createdBy: 'admin@localhost.com',
                createdDate: '2026-12-20T10:00:00Z',
                gitCommitSha: 'abcdef1234567890',
                gitRef: 'main',
                id: '72',
                projectVersion: 7,
            },
            {
                appId: '5',
                createdBy: 'admin@localhost.com',
                createdDate: '2026-12-19T10:00:00Z',
                gitCommitSha: null,
                gitRef: null,
                id: '71',
                projectVersion: 6,
            },
        ];
    });

    it('lists the project versions that carry the app, with the commit of a standalone app', () => {
        render(<AppVersionsTab app={{id: '5', kind: 'STANDALONE'} as never} />);

        expect(vi.mocked(useAppVersionsQuery)).toHaveBeenCalledWith({appId: '5'});

        const rows = screen.getAllByRole('listitem');

        expect(rows[0]).toHaveTextContent('V7');
        expect(rows[0]).toHaveTextContent('main @ abcdef12');
        expect(rows[1]).toHaveTextContent('V6');
        expect(rows[1]).toHaveTextContent('No commit recorded');
    });

    it('shows no commit for an app ByteChef runs', () => {
        render(<AppVersionsTab app={{id: '5', kind: 'BYTECHEF'} as never} />);

        expect(screen.queryByText('No commit recorded')).not.toBeInTheDocument();
        expect(screen.getAllByRole('listitem')).toHaveLength(2);
    });

    it('says when the app was never published', () => {
        hoisted.appVersions = [];

        render(<AppVersionsTab app={{id: '5', kind: 'BYTECHEF'} as never} />);

        expect(screen.getByText('Not published yet')).toBeInTheDocument();
    });
});

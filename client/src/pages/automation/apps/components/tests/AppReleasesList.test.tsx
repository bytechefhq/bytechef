import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    waitFor,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {appDeploymentsRefetchInterval} from '../../hooks/useAppDeployments';
import AppReleasesList from '../AppReleasesList';

const hoisted = vi.hoisted(() => ({
    useAppReleasesQueryMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppReleasesQuery: hoisted.useAppReleasesQueryMock,
    useCancelAppReleaseMutation: vi.fn(),
}));

const {useCancelAppReleaseMutation} = await import('@/shared/middleware/graphql');

const cancelMutation = stubMutation(vi.mocked(useCancelAppReleaseMutation));

const deployableProps = {
    appInstanceId: '21',
    canDeploy: true,
};

const deployment = (overrides: Record<string, unknown>) => ({
    appInstanceId: '21',
    appVersion: {id: '1', projectVersion: 1},
    createdBy: 'ci-bot',
    createdDate: '2026-11-10T10:00:00Z',
    current: false,
    errorMessage: null,
    finishedDate: '2026-11-10T10:05:00Z',
    id: '1',
    provider: 'EXTERNAL',
    status: 'READY',
    url: null,
    ...overrides,
});

const mockDeployments = (appDeployments: Array<Record<string, unknown>>) => {
    hoisted.useAppReleasesQueryMock.mockReturnValue({
        data: {appReleases: appDeployments},
        error: null,
        isLoading: false,
    });
};

describe('AppReleasesList', () => {
    beforeEach(() => {
        hoisted.useAppReleasesQueryMock.mockReset();
        cancelMutation.mutate.mockReset();
        windowResizeObserver();
        mockScrollIntoView();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('polls the list every 5 seconds only while a release is queued or building', () => {
        mockDeployments([deployment({status: 'BUILDING'})]);

        render(<AppReleasesList appInstanceId="21" />);

        expect(hoisted.useAppReleasesQueryMock).toHaveBeenCalledWith(
            {appInstanceId: '21', limit: 50},
            expect.objectContaining({refetchInterval: appDeploymentsRefetchInterval})
        );

        const queryWith = (statuses: string[]) => ({
            state: {
                data: {
                    appReleases: statuses.map((status, index) => deployment({id: String(index), status})) as never,
                },
            },
        });

        expect(appDeploymentsRefetchInterval(queryWith(['READY', 'QUEUED']))).toBe(5000);
        expect(appDeploymentsRefetchInterval(queryWith(['BUILDING']))).toBe(5000);
        expect(appDeploymentsRefetchInterval(queryWith(['READY', 'FAILED', 'CANCELED']))).toBe(false);
        expect(appDeploymentsRefetchInterval(queryWith([]))).toBe(false);
        expect(appDeploymentsRefetchInterval({state: {}})).toBe(false);
    });

    it('refetches the apps of the deployment once the last release in progress finishes', async () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        mockDeployments([deployment({status: 'BUILDING'})]);

        const {rerender} = render(<AppReleasesList appInstanceId="21" />);

        expect(invalidateQueriesSpy).not.toHaveBeenCalled();

        mockDeployments([deployment({status: 'READY'})]);

        rerender(<AppReleasesList appInstanceId="21" />);

        await waitFor(() => {
            expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['projectDeploymentApps']});
        });
    });

    it('hides Cancel without APP_DEPLOY', () => {
        mockDeployments([deployment({id: '2', status: 'READY'}), deployment({id: '1', status: 'QUEUED'})]);

        render(<AppReleasesList {...deployableProps} canDeploy={false} />);

        expect(screen.queryByRole('button', {name: /Cancel/})).not.toBeInTheDocument();
    });

    it('offers Cancel only on queued or building releases and cancels after confirmation', async () => {
        mockDeployments([
            deployment({appVersion: {id: '3', projectVersion: 3}, id: '13', status: 'BUILDING'}),
            deployment({appVersion: {id: '2', projectVersion: 2}, id: '12', status: 'CANCELED'}),
            deployment({appVersion: {id: '1', projectVersion: 1}, current: true, id: '11', status: 'READY'}),
        ]);

        render(<AppReleasesList {...deployableProps} />);

        const cancelButtons = screen.getAllByRole('button', {name: /^Cancel the release/});

        expect(cancelButtons).toHaveLength(1);
        expect(cancelButtons[0]).toHaveAccessibleName('Cancel the release of v3');

        await userEvent.click(cancelButtons[0]);

        const confirmation = await screen.findByRole('alertdialog');

        expect(cancelMutation.mutate).not.toHaveBeenCalled();

        await userEvent.click(within(confirmation).getByRole('button', {name: 'Cancel release'}));

        expect(cancelMutation.mutate).toHaveBeenCalledWith({appInstanceId: '21', appReleaseId: '13'});
    });

    it('renders a provider error message that looks like markup as plain text', () => {
        const errorMessage = '<img src=x onerror="alert(1)"><a href="https://evil.example.com">click</a>';

        mockDeployments([deployment({errorMessage, provider: 'DEPLOY_HOOK', status: 'FAILED'})]);

        const {container} = render(<AppReleasesList {...deployableProps} />);

        expect(screen.getByText(errorMessage)).toBeInTheDocument();
        expect(container.querySelector('img')).toBeNull();
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
        expect(screen.getByText('Deploy hook')).toBeInTheDocument();
    });

    it('lists the releases newest first with version, status, who started it and the link', () => {
        mockDeployments([
            deployment({
                appVersion: {id: '2', projectVersion: 2},
                createdDate: '2026-11-12T10:00:00Z',
                current: true,
                id: '2',
                provider: 'VERCEL',
                url: 'https://new.example.com',
            }),
            deployment({id: '1', url: 'https://old.example.com'}),
        ]);

        render(<AppReleasesList appInstanceId="21" />);

        expect(hoisted.useAppReleasesQueryMock).toHaveBeenCalledWith(
            {appInstanceId: '21', limit: 50},
            expect.objectContaining({placeholderData: expect.anything()})
        );

        const rows = screen.getAllByRole('row').slice(1);

        expect(rows).toHaveLength(2);
        expect(within(rows[0]).getByText('v2')).toBeInTheDocument();
        expect(within(rows[0]).getByText('Ready')).toBeInTheDocument();
        expect(within(rows[0]).getByText('Vercel')).toBeInTheDocument();
        expect(within(rows[0]).getByText('ci-bot')).toBeInTheDocument();
        expect(within(rows[0]).getByRole('link', {name: 'https://new.example.com'})).toHaveAttribute(
            'href',
            'https://new.example.com'
        );
        expect(within(rows[1]).getByText('v1')).toBeInTheDocument();
    });

    it('opens the link in a new tab without an opener', () => {
        mockDeployments([deployment({url: 'http://plain.example.com'})]);

        render(<AppReleasesList appInstanceId="21" />);

        const link = screen.getByRole('link', {name: 'http://plain.example.com'});

        expect(link).toHaveAttribute('target', '_blank');
        expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    });

    it('renders a url that is not http or https as plain text', () => {
        mockDeployments([deployment({url: 'javascript:alert(1)'})]);

        render(<AppReleasesList appInstanceId="21" />);

        expect(screen.getByText('javascript:alert(1)')).toBeInTheDocument();
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
    });

    it('shows the error message of a failed release', () => {
        mockDeployments([deployment({errorMessage: 'Build exited with code 1', status: 'FAILED'})]);

        render(<AppReleasesList appInstanceId="21" />);

        expect(screen.getByText('Failed')).toBeInTheDocument();
        expect(screen.getByText('Build exited with code 1')).toBeInTheDocument();
    });

    it('explains when releases start when there are none', () => {
        mockDeployments([]);

        render(<AppReleasesList appInstanceId="21" />);

        expect(screen.getByRole('heading', {name: 'No releases yet'})).toBeInTheDocument();
        expect(
            screen.getByText(
                'A release starts when this project deployment moves to a version of the app, or when the app is switched on.'
            )
        ).toBeInTheDocument();
        expect(screen.queryByText('The releases of this app, newest first.')).not.toBeInTheDocument();
        expect(screen.queryByRole('table')).not.toBeInTheDocument();
    });

    it.each(['HTTP://example.com', 'data:text/html,hello'])('renders %s as plain text without a link', (url) => {
        mockDeployments([deployment({url})]);

        render(<AppReleasesList appInstanceId="21" />);

        expect(screen.getByText(url)).toBeInTheDocument();
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
    });

    it('shows more rows by asking for the next limit and stops at the server maximum', async () => {
        const fullPage = (size: number) =>
            Array.from({length: size}, (_unused, index) => deployment({id: String(index + 1)}));

        hoisted.useAppReleasesQueryMock.mockImplementation(({limit}: {limit: number}) => ({
            data: {appReleases: fullPage(limit)},
            error: null,
            isLoading: false,
        }));

        render(<AppReleasesList appInstanceId="21" />);

        await userEvent.click(screen.getByRole('button', {name: 'Show more'}));

        expect(hoisted.useAppReleasesQueryMock).toHaveBeenLastCalledWith(
            {appInstanceId: '21', limit: 100},
            expect.anything()
        );

        await userEvent.click(screen.getByRole('button', {name: 'Show more'}));

        expect(hoisted.useAppReleasesQueryMock).toHaveBeenLastCalledWith(
            {appInstanceId: '21', limit: 200},
            expect.anything()
        );
        expect(screen.queryByRole('button', {name: 'Show more'})).not.toBeInTheDocument();
        expect(screen.getByText('Only the newest 200 releases are shown.')).toBeInTheDocument();
    });

    it('offers no Show more when fewer rows than the limit come back', () => {
        mockDeployments([deployment({id: '1'})]);

        render(<AppReleasesList appInstanceId="21" />);

        expect(screen.queryByRole('button', {name: 'Show more'})).not.toBeInTheDocument();
    });

    it('says a release starts by itself only when the app has a host that releases it', () => {
        mockDeployments([]);

        const {rerender} = render(<AppReleasesList appInstanceId="21" />);

        expect(
            screen.getByText(
                'A release starts when this project deployment moves to a version of the app, or when the app is switched on.'
            )
        ).toBeInTheDocument();

        rerender(<AppReleasesList appInstanceId="21" recordedByHand />);

        expect(
            screen.getByText(
                'This app has no connected host, so nothing starts a release here. Record each release from CI or the command line with "bytechef automation app release record --commit <sha>".'
            )
        ).toBeInTheDocument();
    });
});

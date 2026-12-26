import {ResponseError} from '@/shared/middleware/automation/configuration';
import {graphQlRequests, neverAnswer, stubGraphQl} from '@/shared/util/graphql-test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook, waitFor} from '@testing-library/react';
import {ReactNode, createElement} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useProjectAppPublishReview from '../useProjectAppPublishReview';

const CHANGED_KEY = 'app:5f1c:outdated:9a8b';

const hoisted = vi.hoisted(() => ({
    contentKey: 'app:5f1c:outdated:9a8b' as string | null,
    publishedProjectVersion: 1,
    scopes: ['APP_MANAGE'],
    sourceKey: 'app:5f1c:unread:1' as string | null,
    state: 'CHANGED',
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7}),
}));

vi.mock('@/shared/edition/useEeEdition', () => ({default: () => true}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({useHasWorkspaceScope: () => true}));

vi.mock('@/shared/middleware/graphqlFetcher', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphqlFetcher')),
    fetcher: (await import('@/shared/util/graphql-test-utils')).stubbedFetcher,
}));

let queryClient: QueryClient;

const wrapper = ({children}: {children: ReactNode}) =>
    createElement(QueryClientProvider, {client: queryClient}, children);

const renderReview = () => renderHook(() => useProjectAppPublishReview(3), {wrapper});

const answers = {
    MyWorkspaceScopes: () => ({myWorkspaceScopes: hoisted.scopes}),
    byteChefAppPublishSource: () => ({
        byteChefAppPublishSource: {
            appId: '5',
            contentKey: hoisted.sourceKey,
            publishedProjectVersion: hoisted.publishedProjectVersion,
        },
    }),
    projectAppPublishReview: () => ({
        projectAppPublishReview: [{appId: '5', contentKey: hoisted.contentKey, state: hoisted.state}],
    }),
};

const refetchAll = () => act(async () => queryClient.refetchQueries());

describe('useProjectAppPublishReview', () => {
    beforeEach(() => {
        queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

        Object.assign(hoisted, {
            contentKey: CHANGED_KEY,
            publishedProjectVersion: 1,
            scopes: ['APP_MANAGE'],
            sourceKey: 'app:5f1c:unread:1',
            state: 'CHANGED',
        });

        stubGraphQl(answers);
    });

    it('asks again when the content key of a review changes', async () => {
        const {result} = renderReview();

        await waitFor(() => expect(result.current.reviews).toHaveLength(1));

        act(() => result.current.toggleContentKey(CHANGED_KEY, true));

        expect(result.current.acknowledgedContentKeys).toEqual([CHANGED_KEY]);
        expect(result.current.blocked).toBe(false);

        hoisted.contentKey = 'app:5f1c:outdated:7c6d';

        await refetchAll();

        await waitFor(() => expect(result.current.acknowledgedContentKeys).toEqual([]));

        expect(result.current.blocked).toBe(true);
    });

    it('reports a review that could not be loaded', async () => {
        stubGraphQl({});

        const {result} = renderReview();

        await waitFor(() => expect(result.current.reviewFailed).toBe(true));
    });

    it('asks for no source and no right while every source has been read', async () => {
        const {result} = renderReview();

        await waitFor(() => expect(result.current.reviews).toHaveLength(1));

        expect(result.current.unreadSources).toBeUndefined();
        expect(graphQlRequests.map((request) => request.operationName)).toEqual(['projectAppPublishReview']);
    });

    describe('with an unread source', () => {
        beforeEach(() => {
            hoisted.contentKey = 'app:5f1c:unread:1';
            hoisted.state = 'SOURCE_UNREAD';
        });

        it('blocks until the source is confirmed and sends its key as an unread key', async () => {
            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            expect(result.current.blocked).toBe(true);

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            expect(result.current.blocked).toBe(false);
            expect(result.current.acknowledgedContentKeys).toEqual([]);
            expect(result.current.acknowledgedUnreadKeys).toEqual(['app:5f1c:unread:1']);
        });

        it.each([
            ['the accepted text', {sourceKey: 'app:5f1c:unread:2'}],
            ['the published text it is compared with', {publishedProjectVersion: 2}],
        ])('takes the confirmation back when a refetch replaces %s', async (_replaced, replacement) => {
            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            Object.assign(hoisted, replacement);

            await refetchAll();

            await waitFor(() => expect(result.current.unreadSources?.confirmedAppIds).toEqual([]));

            expect(result.current.acknowledgedUnreadKeys).toEqual([]);
            expect(result.current.blocked).toBe(true);
        });

        it('confirms nothing before the source has loaded', async () => {
            stubGraphQl({...answers, byteChefAppPublishSource: neverAnswer});

            const {result} = renderReview();

            await waitFor(() => expect(result.current.unreadSources?.canManage).toBe(true));

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            expect(result.current.acknowledgedUnreadKeys).toEqual([]);
            expect(result.current.blocked).toBe(true);
        });

        it('confirms nothing that was not shown or could not be shown', async () => {
            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            expect(result.current.blocked).toBe(true);

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            expect(result.current.blocked).toBe(false);

            act(() => result.current.unreadSources?.onShowFailed('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            expect(result.current.unreadSources?.failedAppIds).toEqual(['5']);
            expect(result.current.unreadSources?.shownAppIds).toEqual([]);
            expect(result.current.blocked).toBe(true);
        });

        it('forgets that a source could not be shown when it is opened again', async () => {
            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            act(() => result.current.unreadSources?.onShowFailed('5'));
            act(() => result.current.unreadSources?.onOpenChange('5', false));

            expect(result.current.unreadSources?.failedAppIds).toEqual(['5']);

            act(() => result.current.unreadSources?.onOpenChange('5', true));

            expect(result.current.unreadSources?.failedAppIds).toEqual([]);

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            expect(result.current.blocked).toBe(false);
        });

        it('forgets that a source could not be shown when another text replaces it', async () => {
            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            act(() => result.current.unreadSources?.onShowFailed('5'));

            hoisted.sourceKey = 'app:5f1c:unread:2';

            await refetchAll();

            await waitFor(() => expect(result.current.unreadSources?.failedAppIds).toEqual([]));

            act(() => result.current.unreadSources?.onShown('5'));

            expect(result.current.unreadSources?.shownAppIds).toEqual(['5']);
        });

        it('forgets what was shown and confirmed after a failed refetch', async () => {
            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            stubGraphQl({projectAppPublishReview: answers.projectAppPublishReview});

            await act(async () => queryClient.refetchQueries({queryKey: ['byteChefAppPublishSource']}));

            await waitFor(() => expect(result.current.unreadSources?.sourceStates.get('5')?.failed).toBe(true));

            stubGraphQl(answers);

            await act(async () => queryClient.refetchQueries({queryKey: ['byteChefAppPublishSource']}));

            await waitFor(() => expect(result.current.unreadSources?.sourceStates.get('5')?.failed).toBe(false));

            expect(result.current.unreadSources?.shownAppIds).toEqual([]);
            expect(result.current.unreadSources?.confirmedAppIds).toEqual([]);
            expect(result.current.blocked).toBe(true);
        });

        it('sends the key of the text that is shown, not the one of an older review', async () => {
            hoisted.sourceKey = 'app:5f1c:unread:2';

            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            expect(result.current.acknowledgedUnreadKeys).toEqual(['app:5f1c:unread:2']);
        });

        it('never asks for the source without APP_MANAGE and stays blocked', async () => {
            hoisted.scopes = ['PROJECT_PUBLISH'];

            const {result} = renderReview();

            await waitFor(() => expect(result.current.unreadSources?.permissionPending).toBe(false));

            expect(result.current.unreadSources?.canManage).toBe(false);
            expect(result.current.blocked).toBe(true);
            expect(graphQlRequests.map((request) => request.operationName)).not.toContain('byteChefAppPublishSource');
        });

        it('takes the confirmation back and loads again when the server refuses the publish as unread', async () => {
            const {result} = renderReview();

            await waitFor(() =>
                expect(result.current.unreadSources?.sourceStates.get('5')?.publishSource).toBeDefined()
            );

            act(() => result.current.unreadSources?.onShown('5'));
            act(() => result.current.unreadSources?.onConfirmedChange?.('5', true));

            graphQlRequests.length = 0;

            await act(async () =>
                result.current.handlePublishError(
                    new ResponseError(new Response(JSON.stringify({entityClass: 'App', errorKey: 191}), {status: 409}))
                )
            );

            expect(result.current.blocked).toBe(true);
            expect(graphQlRequests.map((request) => request.operationName).sort()).toEqual([
                'byteChefAppPublishSource',
                'projectAppPublishReview',
            ]);
        });
    });
});

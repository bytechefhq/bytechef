import useAppsLeavingDraft from '@/pages/automation/apps/hooks/useAppsLeavingDraft';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {renderHook, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode, createElement} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

type AnswerType = () => Promise<unknown>;

const hoisted = vi.hoisted(() => ({
    answers: {} as Record<string, () => Promise<unknown>>,
    canViewApps: true,
    requests: [] as string[],
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        scope === 'APP_VIEW' && hoisted.canViewApps,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (document: unknown) => () => {
        const operationName = /query (\w+)/.exec(String(document))?.[1] ?? '';

        hoisted.requests.push(operationName);

        return hoisted.answers[operationName]();
    },
}));

const fail: AnswerType = () => Promise.reject(new Error('Not available'));

const renderAppsLeavingDraft = () => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    return renderHook(() => useAppsLeavingDraft({enabled: true, projectId: 3, projectVersion: 2}), {
        wrapper: ({children}: {children: ReactNode}) =>
            createElement(QueryClientProvider, {client: queryClient}, children),
    });
};

describe('useAppsLeavingDraft', () => {
    beforeEach(() => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}} as never);
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        hoisted.answers = {
            appVersions: () => Promise.resolve({appVersions: []}),
            appsLeavingDraftCount: () => Promise.resolve({appsLeavingDraftCount: 2}),
            projectApps: () => Promise.resolve({projectApps: [{id: '5', name: 'Invoice approvals'}]}),
        };
        hoisted.canViewApps = true;
        hoisted.requests = [];
    });

    it('reports loading until the versions of every app are known', async () => {
        let resolveVersions: ((value: unknown) => void) | undefined;

        hoisted.answers.appVersions = () =>
            new Promise((resolve) => {
                resolveVersions = resolve;
            });

        const {result} = renderAppsLeavingDraft();

        await waitFor(() => expect(resolveVersions).toBeDefined());

        expect(result.current.loading).toBe(true);
        expect(result.current.apps).toEqual([]);

        resolveVersions?.({appVersions: []});

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current.apps).toEqual([{appId: '5', name: 'Invoice approvals', neverPublished: true}]);
        expect(result.current.error).toBe(false);
        expect(result.current.hiddenAppsCount).toBe(0);
        expect(hoisted.requests).not.toContain('appsLeavingDraftCount');
    });

    it.each(['projectApps', 'appVersions'])('reports an error when %s cannot be read', async (operationName) => {
        hoisted.answers[operationName] = fail;

        const {result} = renderAppsLeavingDraft();

        await waitFor(() => expect(result.current.error).toBe(true));
    });

    it('counts the apps for a person who cannot view apps, without asking for their names', async () => {
        hoisted.canViewApps = false;

        const {result} = renderAppsLeavingDraft();

        expect(result.current.loading).toBe(true);

        await waitFor(() => expect(result.current.hiddenAppsCount).toBe(2));

        expect(result.current.apps).toEqual([]);
        expect(result.current.loading).toBe(false);
        expect(hoisted.requests).toEqual(['appsLeavingDraftCount']);
    });

    it('reports an error when the apps cannot be counted', async () => {
        hoisted.canViewApps = false;
        hoisted.answers.appsLeavingDraftCount = fail;

        const {result} = renderAppsLeavingDraft();

        await waitFor(() => expect(result.current.error).toBe(true));
    });
});

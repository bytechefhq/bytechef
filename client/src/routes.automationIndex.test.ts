import loadAutomationIndexRedirect from '@/pages/automation/getting-started/loadAutomationIndexRedirect';
import {redirectAutomationIndex} from '@/routes';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {QueryClient} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/pages/automation/getting-started/loadAutomationIndexRedirect', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/pages/automation/getting-started/loadAutomationIndexRedirect')>()),
    default: vi.fn(async () => 'projects'),
}));

const loadedInfo = (edition: EditionType, aiHubEnabled: boolean) => ({
    ai: {copilot: {enabled: aiHubEnabled}, hub: {enabled: aiHubEnabled}, knowledgeBase: {enabled: false}},
    application: {edition},
    loading: false,
});

const redirectTarget = async () => {
    const response = (await redirectAutomationIndex(new QueryClient())) as Response;

    return response.headers.get('Location');
};

describe('redirectAutomationIndex', () => {
    beforeEach(() => {
        applicationInfoStore.setState(loadedInfo(EditionType.EE, true));
    });

    it.each(['projects', 'getting-started', 'deployments'])(
        'redirects to %s on the EE edition with the AI Hub enabled',
        async (path) => {
            vi.mocked(loadAutomationIndexRedirect).mockResolvedValueOnce(path);

            expect(await redirectTarget()).toBe(path);
        }
    );

    it('redirects to projects on the CE edition', async () => {
        applicationInfoStore.setState(loadedInfo(EditionType.CE, false));

        expect(await redirectTarget()).toBe('projects');
    });
});

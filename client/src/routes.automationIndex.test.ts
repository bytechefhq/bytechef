import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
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
        useAiHubSettingsStore.setState({firstPage: false});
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

    describe('when the user made the AI Hub the first page', () => {
        beforeEach(() => {
            useAiHubSettingsStore.setState({firstPage: true});
        });

        it.each([
            ['projects', 'ai-hub'],
            ['deployments', 'ai-hub'],
            ['getting-started', 'getting-started'],
        ])('turns %s into %s', async (path, expectedPath) => {
            vi.mocked(loadAutomationIndexRedirect).mockResolvedValueOnce(path);

            expect(await redirectTarget()).toBe(expectedPath);
        });

        it.each([
            ['the AI Hub is turned off', EditionType.EE, false],
            ['the edition is CE', EditionType.CE, true],
        ])('redirects to projects when %s', async (_reason, edition, aiHubEnabled) => {
            applicationInfoStore.setState(loadedInfo(edition, aiHubEnabled));

            expect(await redirectTarget()).toBe('projects');
        });

        it('loads the application info before deciding', async () => {
            const getApplicationInfo = vi.fn(async () => {
                applicationInfoStore.setState(loadedInfo(EditionType.EE, true));
            });

            applicationInfoStore.setState({application: null, getApplicationInfo});

            vi.mocked(loadAutomationIndexRedirect).mockResolvedValueOnce('deployments');

            expect(await redirectTarget()).toBe('ai-hub');
            expect(getApplicationInfo).toHaveBeenCalledOnce();
        });

        it('keeps the usual page when the application info cannot be loaded', async () => {
            applicationInfoStore.setState({
                application: null,
                getApplicationInfo: vi.fn().mockRejectedValue(new Error('offline')),
            });

            expect(await redirectTarget()).toBe('projects');
        });
    });
});

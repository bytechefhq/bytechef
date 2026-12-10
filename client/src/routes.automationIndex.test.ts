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
        applicationInfoStore.setState({
            ...loadedInfo(EditionType.CE, false),
            application: null,
            getApplicationInfo: vi.fn(),
        });
    });

    it('redirects to the AI Hub on the EE edition with the AI Hub enabled', async () => {
        applicationInfoStore.setState(loadedInfo(EditionType.EE, true));

        expect(await redirectTarget()).toBe('ai-hub');
    });

    it('redirects to Getting Started on the EE edition with the AI Hub enabled until it is completed', async () => {
        applicationInfoStore.setState(loadedInfo(EditionType.EE, true));

        vi.mocked(loadAutomationIndexRedirect).mockResolvedValueOnce('getting-started');

        expect(await redirectTarget()).toBe('getting-started');
    });

    it('redirects to the AI Hub instead of deployments outside the development environment', async () => {
        applicationInfoStore.setState(loadedInfo(EditionType.EE, true));

        vi.mocked(loadAutomationIndexRedirect).mockResolvedValueOnce('deployments');

        expect(await redirectTarget()).toBe('ai-hub');
    });

    it('redirects to projects on the CE edition', async () => {
        applicationInfoStore.setState(loadedInfo(EditionType.CE, true));

        expect(await redirectTarget()).toBe('projects');
    });

    it('redirects to projects on the EE edition with the AI Hub disabled', async () => {
        applicationInfoStore.setState(loadedInfo(EditionType.EE, false));

        expect(await redirectTarget()).toBe('projects');
    });

    it('fetches the application info itself when it was never requested, then decides', async () => {
        const getApplicationInfo = vi.fn(async () => {
            applicationInfoStore.setState(loadedInfo(EditionType.EE, true));
        });

        applicationInfoStore.setState({getApplicationInfo});

        expect(await redirectTarget()).toBe('ai-hub');
        expect(getApplicationInfo).toHaveBeenCalledTimes(1);
    });

    it('redirects to projects when the application info request leaves no application', async () => {
        const getApplicationInfo = vi.fn(async () => undefined);

        applicationInfoStore.setState({application: null, getApplicationInfo, loading: true});

        expect(await redirectTarget()).toBe('projects');
        expect(getApplicationInfo).toHaveBeenCalledTimes(1);
    });
});

import {redirectWhenAssetFilesDisabled} from '@/routes';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const loadedInfo = (assetFileEnabled: boolean) => ({
    application: {edition: EditionType.CE},
    assetFile: {enabled: assetFileEnabled},
    loading: false,
});

describe('redirectWhenAssetFilesDisabled', () => {
    beforeEach(() => {
        applicationInfoStore.setState({
            ...loadedInfo(true),
            application: null,
            getApplicationInfo: vi.fn(),
        });
    });

    it('opens the Files page while asset files are enabled', async () => {
        applicationInfoStore.setState(loadedInfo(true));

        expect(await redirectWhenAssetFilesDisabled()).toBeNull();
    });

    it('redirects to the automation index when asset files are disabled', async () => {
        applicationInfoStore.setState(loadedInfo(false));

        const response = (await redirectWhenAssetFilesDisabled()) as Response;

        expect(response.headers.get('Location')).toBe('/automation');
    });

    it('fetches the application info itself when it was never requested, then decides', async () => {
        const getApplicationInfo = vi.fn(async () => {
            applicationInfoStore.setState(loadedInfo(false));
        });

        applicationInfoStore.setState({getApplicationInfo});

        const response = (await redirectWhenAssetFilesDisabled()) as Response;

        expect(response.headers.get('Location')).toBe('/automation');
        expect(getApplicationInfo).toHaveBeenCalledTimes(1);
    });
});

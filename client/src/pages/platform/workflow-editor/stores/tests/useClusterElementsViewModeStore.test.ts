import {describe, expect, it, vi} from 'vitest';

import useClusterElementsViewModeStore from '../useClusterElementsViewModeStore';

describe('useClusterElementsViewModeStore', () => {
    it('shows cluster elements inline by default', async () => {
        vi.resetModules();

        const {default: freshStore} = await import('../useClusterElementsViewModeStore');

        expect(freshStore.getState().clusterElementsViewMode).toBe('box');
    });

    it('switches between box mode and the dialog editor', () => {
        useClusterElementsViewModeStore.getState().setClusterElementsViewMode('box');

        expect(useClusterElementsViewModeStore.getState().clusterElementsViewMode).toBe('box');

        useClusterElementsViewModeStore.getState().setClusterElementsViewMode('dialog');

        expect(useClusterElementsViewModeStore.getState().clusterElementsViewMode).toBe('dialog');
    });
});

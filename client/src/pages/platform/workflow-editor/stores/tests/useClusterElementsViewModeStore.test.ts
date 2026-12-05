import {describe, expect, it, vi} from 'vitest';

import useClusterElementsViewModeStore from '../useClusterElementsViewModeStore';

describe('useClusterElementsViewModeStore', () => {
    it('opens cluster elements in the editor dialog even when box mode was stored earlier', async () => {
        window.localStorage.setItem(
            'bytechef.cluster-elements-view-mode',
            JSON.stringify({state: {clusterElementsViewMode: 'box'}, version: 0})
        );

        vi.resetModules();

        const {default: freshStore} = await import('../useClusterElementsViewModeStore');

        expect(freshStore.getState().clusterElementsViewMode).toBe('dialog');

        window.localStorage.removeItem('bytechef.cluster-elements-view-mode');
    });

    it('switches between box mode and the dialog editor', () => {
        useClusterElementsViewModeStore.getState().setClusterElementsViewMode('box');

        expect(useClusterElementsViewModeStore.getState().clusterElementsViewMode).toBe('box');

        useClusterElementsViewModeStore.getState().setClusterElementsViewMode('dialog');

        expect(useClusterElementsViewModeStore.getState().clusterElementsViewMode).toBe('dialog');
    });
});

import {beforeEach, describe, expect, it} from 'vitest';

import useAiHubSettingsStore from '../useAiHubSettingsStore';

describe('useAiHubSettingsStore', () => {
    beforeEach(() => {
        useAiHubSettingsStore.setState({artifactsCardCollapsed: false, artifactsCardHidden: false});
    });

    it('toggles the artifacts card collapsed flag', () => {
        useAiHubSettingsStore.getState().setArtifactsCardCollapsed(true);

        expect(useAiHubSettingsStore.getState().artifactsCardCollapsed).toBe(true);
    });

    it('hides the artifacts card by default', () => {
        expect(useAiHubSettingsStore.getInitialState().artifactsCardHidden).toBe(true);
    });

    it('hides the artifacts card for settings saved before it was hidden by default', () => {
        const migrate = useAiHubSettingsStore.persist.getOptions().migrate!;

        expect(migrate({artifactsCardCollapsed: true, artifactsCardHidden: false}, 0)).toEqual({
            artifactsCardCollapsed: true,
            artifactsCardHidden: true,
        });
        expect(migrate({artifactsCardCollapsed: false, artifactsCardHidden: false}, 1)).toEqual({
            artifactsCardCollapsed: false,
            artifactsCardHidden: false,
        });
    });

    it('toggles the artifacts card hidden flag', () => {
        useAiHubSettingsStore.getState().setArtifactsCardHidden(true);

        expect(useAiHubSettingsStore.getState().artifactsCardHidden).toBe(true);
    });
});

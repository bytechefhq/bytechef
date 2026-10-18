import {beforeEach, describe, expect, it} from 'vitest';

import {aiHubComposerStore} from '../useAiHubComposerStore';

describe('useAiHubComposerStore', () => {
    beforeEach(() => {
        aiHubComposerStore.setState({resourcePickerOpen: false});
    });

    describe('setResourcePickerOpen', () => {
        it('toggles the picker open flag', () => {
            aiHubComposerStore.getState().setResourcePickerOpen(true);

            expect(aiHubComposerStore.getState().resourcePickerOpen).toBe(true);

            aiHubComposerStore.getState().setResourcePickerOpen(false);

            expect(aiHubComposerStore.getState().resourcePickerOpen).toBe(false);
        });
    });
});

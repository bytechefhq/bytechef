import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Appearance from '../Appearance';

vi.mock('@/shared/providers/theme-provider', () => ({
    useTheme: () => ({setTheme: vi.fn(), theme: 'light'}),
}));

const setApplicationInfo = (edition: EditionType, aiHubEnabled: boolean) =>
    applicationInfoStore.setState({
        ai: {copilot: {enabled: false}, hub: {enabled: aiHubEnabled}, knowledgeBase: {enabled: false}},
        application: {edition},
    });

const renderAppearance = () =>
    render(
        <MemoryRouter>
            <Appearance />
        </MemoryRouter>
    );

describe('Appearance', () => {
    beforeEach(() => {
        setApplicationInfo(EditionType.EE, true);
        useAiHubSettingsStore.setState({firstPage: false, firstPageMessageDismissed: false});
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: false}, loadingFlags: {}});
        useNewLayoutStore.setState({cardDismissed: false, enabled: false, optedOut: false});
    });

    it('switches the AI Hub first page on and off', async () => {
        renderAppearance();

        const firstPageSwitch = screen.getByRole('switch', {name: /Open the AI Hub first/});

        await userEvent.click(firstPageSwitch);

        expect(useAiHubSettingsStore.getState().firstPage).toBe(true);

        await userEvent.click(firstPageSwitch);

        expect(useAiHubSettingsStore.getState()).toMatchObject({firstPage: false, firstPageMessageDismissed: true});
    });

    it.each([
        ['the AI Hub is turned off', EditionType.EE, false],
        ['the edition is CE', EditionType.CE, true],
    ])('hides the switch when %s', (_reason, edition, aiHubEnabled) => {
        setApplicationInfo(edition, aiHubEnabled);

        renderAppearance();

        expect(screen.queryByRole('switch', {name: /Open the AI Hub first/})).not.toBeInTheDocument();
    });

    it('switches the new layout on and off', async () => {
        renderAppearance();

        const newLayoutSwitch = screen.getByRole('switch', {name: /Use the new layout/});

        expect(newLayoutSwitch).not.toBeChecked();

        await userEvent.click(newLayoutSwitch);

        expect(newLayoutSwitch).toBeChecked();
        expect(useNewLayoutStore.getState()).toMatchObject({enabled: true, optedOut: false});

        await userEvent.click(newLayoutSwitch);

        expect(newLayoutSwitch).not.toBeChecked();
        expect(useNewLayoutStore.getState()).toMatchObject({enabled: false, optedOut: true});
    });

    it('turns the new layout off for a user whose flag is already on', async () => {
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderAppearance();

        const newLayoutSwitch = screen.getByRole('switch', {name: /Use the new layout/});

        expect(newLayoutSwitch).toBeChecked();

        await userEvent.click(newLayoutSwitch);

        expect(newLayoutSwitch).not.toBeChecked();
    });

    it('hides the new layout switch while the flag is still being resolved', () => {
        featureFlagsStore.setState({featureFlags: {}, loadingFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderAppearance();

        expect(screen.queryByRole('switch', {name: /Use the new layout/})).not.toBeInTheDocument();
    });
});

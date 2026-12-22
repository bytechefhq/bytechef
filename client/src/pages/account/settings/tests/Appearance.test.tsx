import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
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

describe('Appearance', () => {
    beforeEach(() => {
        setApplicationInfo(EditionType.EE, true);
        useAiHubSettingsStore.setState({firstPage: false, firstPageMessageDismissed: false});
    });

    it('switches the AI Hub first page on and off', async () => {
        render(<Appearance />);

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

        render(<Appearance />);

        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
    });
});

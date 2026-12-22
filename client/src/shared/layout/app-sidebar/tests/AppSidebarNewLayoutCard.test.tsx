import {SidebarProvider} from '@/components/ui/sidebar';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore, useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

import AppSidebarNewLayoutCard from '../AppSidebarNewLayoutCard';

const FeatureFlagValue = () => <div>{useFeatureFlagsStore()(NEW_LAYOUT_FEATURE_FLAG) ? 'flag on' : 'flag off'}</div>;

const renderCard = (sidebarOpen = true) =>
    render(
        <MemoryRouter>
            <SidebarProvider defaultOpen={sidebarOpen}>
                <AppSidebarNewLayoutCard />
            </SidebarProvider>

            <FeatureFlagValue />
        </MemoryRouter>
    );

const getPersistedState = () => JSON.parse(localStorage.getItem('bytechef.new-layout')!).state;

describe('AppSidebarNewLayoutCard', () => {
    beforeEach(() => {
        applicationInfoStore.setState({featureFlags: {}});
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: false}, loadingFlags: {}});
        useNewLayoutStore.setState({
            cardDismissed: false,
            enabled: false,
            optedOut: false,
            switchBackCardDismissed: false,
        });
    });

    it('turns the new layout on, remembers it and hides the card', async () => {
        renderCard();

        expect(screen.getByText('flag off')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Enable'}));

        expect(screen.getByText('flag on')).toBeInTheDocument();
        expect(screen.queryByText('Try the new layout')).not.toBeInTheDocument();
        expect(getPersistedState().enabled).toBe(true);
    });

    it('stays hidden after it is dismissed and leaves the flag off', async () => {
        renderCard();

        await userEvent.click(screen.getByRole('button', {name: 'Dismiss'}));

        expect(screen.queryByText('Try the new layout')).not.toBeInTheDocument();
        expect(screen.getByText('flag off')).toBeInTheDocument();
        expect(getPersistedState().cardDismissed).toBe(true);
    });

    it('expands the collapsed sidebar from the icon to show the card', async () => {
        renderCard(false);

        expect(screen.queryByRole('button', {name: 'Enable'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Try the new layout'}));

        expect(screen.getByRole('button', {name: 'Enable'})).toBeInTheDocument();
        expect(screen.getByText('flag off')).toBeInTheDocument();
    });

    it('shows no icon in the collapsed sidebar after the card is dismissed', () => {
        useNewLayoutStore.setState({cardDismissed: true});

        renderCard(false);

        expect(screen.queryByRole('button', {name: 'Try the new layout'})).not.toBeInTheDocument();
    });

    it('is hidden when the server turns the flag on', () => {
        applicationInfoStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderCard();

        expect(screen.queryByText('Try the new layout')).not.toBeInTheDocument();
    });

    it('is hidden when PostHog turns the flag on', () => {
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderCard();

        expect(screen.queryByText('Try the new layout')).not.toBeInTheDocument();
    });

    it('switches back to the old layout from the box shown on the new layout', async () => {
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderCard();

        expect(screen.getByText('flag on')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Switch back'}));

        expect(screen.getByText('flag off')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Switch back'})).not.toBeInTheDocument();
        expect(screen.getByText('Try the new layout')).toBeInTheDocument();
    });

    it('keeps the new layout on when the switch back box is dismissed', async () => {
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderCard();

        await userEvent.click(screen.getByRole('button', {name: 'Dismiss'}));

        expect(screen.queryByRole('button', {name: 'Switch back'})).not.toBeInTheDocument();
        expect(screen.getByText('flag on')).toBeInTheDocument();
        expect(getPersistedState().switchBackCardDismissed).toBe(true);
        expect(getPersistedState().cardDismissed).toBe(false);
    });

    it('shows no switch back box in the collapsed sidebar', () => {
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderCard(false);

        expect(screen.queryByRole('button', {name: 'Switch back'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Try the new layout'})).not.toBeInTheDocument();
    });

    it('is hidden while the flag is still being resolved', () => {
        featureFlagsStore.setState({featureFlags: {}, loadingFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        renderCard();

        expect(screen.queryByText('Try the new layout')).not.toBeInTheDocument();
    });
});

import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore, useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {act, renderHook} from '@testing-library/react';
import {type ReactNode} from 'react';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

import useNewLayout from '../useNewLayout';

const renderNewLayout = (initialEntry: string) =>
    renderHook(
        () => ({
            flagEnabled: useFeatureFlagsStore()(NEW_LAYOUT_FEATURE_FLAG),
            location: useLocation(),
            newLayout: useNewLayout(),
        }),
        {
            wrapper: ({children}: {children: ReactNode}) => (
                <MemoryRouter initialEntries={[initialEntry]}>{children}</MemoryRouter>
            ),
        }
    );

describe('useNewLayout', () => {
    beforeEach(() => {
        applicationInfoStore.setState({featureFlags: {}});
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: false}, loadingFlags: {}});
        useNewLayoutStore.setState({cardDismissed: false, enabled: true, optedOut: false});
    });

    it('returns to the original page with its query when the new layout is turned off', () => {
        const {result} = renderNewLayout('/automation/projects2?categoryId=3');

        expect(result.current.newLayout.canDisable).toBe(true);

        act(() => result.current.newLayout.disable());

        expect(useNewLayoutStore.getState().enabled).toBe(false);
        expect(result.current.location.pathname).toBe('/automation/projects');
        expect(result.current.location.search).toBe('?categoryId=3');
        expect(result.current.newLayout.showCard).toBe(true);
    });

    it.each([
        ['the server', () => applicationInfoStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}})],
        ['PostHog', () => featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}})],
    ])('switches back and forth when %s turns the flag on', (_source, turnFlagOn) => {
        turnFlagOn();
        useNewLayoutStore.setState({enabled: false});

        const {result} = renderNewLayout('/automation/projects2');

        expect(result.current.flagEnabled).toBe(true);
        expect(result.current.newLayout.canDisable).toBe(true);
        expect(result.current.newLayout.canEnable).toBe(false);

        act(() => result.current.newLayout.disable());

        expect(result.current.flagEnabled).toBe(false);
        expect(result.current.location.pathname).toBe('/automation/projects');
        expect(result.current.newLayout.canEnable).toBe(true);
        expect(result.current.newLayout.showCard).toBe(true);

        act(() => result.current.newLayout.enable());

        expect(result.current.flagEnabled).toBe(true);
        expect(result.current.newLayout.showCard).toBe(false);
    });

    it('keeps the new layout on for a user who only dismissed the card before the flag was turned on', () => {
        useNewLayoutStore.setState({cardDismissed: true, enabled: false});
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        const {result} = renderNewLayout('/automation/projects2');

        expect(result.current.flagEnabled).toBe(true);
    });

    it('offers no switch while the flag is still being resolved', () => {
        useNewLayoutStore.setState({enabled: false});
        featureFlagsStore.setState({featureFlags: {}, loadingFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        const {result} = renderNewLayout('/automation/projects');

        expect(result.current.newLayout.canDisable).toBe(false);
        expect(result.current.newLayout.canEnable).toBe(false);
    });
});

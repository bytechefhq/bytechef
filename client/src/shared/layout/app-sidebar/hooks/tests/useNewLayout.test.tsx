import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {act, renderHook} from '@testing-library/react';
import {type ReactNode} from 'react';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

import useNewLayout from '../useNewLayout';

const renderNewLayout = (initialEntry: string) =>
    renderHook(() => ({location: useLocation(), newLayout: useNewLayout()}), {
        wrapper: ({children}: {children: ReactNode}) => (
            <MemoryRouter initialEntries={[initialEntry]}>{children}</MemoryRouter>
        ),
    });

describe('useNewLayout', () => {
    beforeEach(() => {
        applicationInfoStore.setState({featureFlags: {}});
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: false}, loadingFlags: {}});
        useNewLayoutStore.setState({cardDismissed: false, enabled: true});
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

    it('offers no way back when the flag is on for everyone', () => {
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: true}});

        const {result} = renderNewLayout('/automation/projects2');

        expect(result.current.newLayout.canDisable).toBe(false);
    });
});

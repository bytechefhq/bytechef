import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {useCommandContext} from '@/shared/command-bar/useCommandContext';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => {
    return {
        storeState: {
            application: {edition: 'CE'} as {edition: string} | null,
            assetFileEnabled: false,
            currentType: undefined as PlatformType | undefined,
            flags: {} as Record<string, boolean>,
            knowledgeBaseEnabled: false,
            localFeatureFlags: {} as Record<string, boolean>,
            pathname: '/automation',
        },
    };
});

interface ApplicationInfoStateI {
    ai: {knowledgeBase: {enabled: boolean}};
    application: {edition: string} | null;
    assetFile: {enabled: boolean};
    featureFlags: Record<string, boolean>;
}

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: ApplicationInfoStateI) => unknown) =>
        selector({
            ai: {knowledgeBase: {enabled: hoisted.storeState.knowledgeBaseEnabled}},
            application: hoisted.storeState.application,
            assetFile: {enabled: hoisted.storeState.assetFileEnabled},
            featureFlags: hoisted.storeState.localFeatureFlags,
        }),
}));

vi.mock('@/pages/home/stores/usePlatformTypeStore', async () => ({
    ...(await vi.importActual<typeof import('@/pages/home/stores/usePlatformTypeStore')>(
        '@/pages/home/stores/usePlatformTypeStore'
    )),
    usePlatformTypeStore: (selector: (state: {currentType: PlatformType | undefined}) => unknown) =>
        selector({currentType: hoisted.storeState.currentType}),
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', async () => {
    const {createStore} = await vi.importActual<typeof import('zustand/vanilla')>('zustand/vanilla');

    return {
        featureFlagsStore: createStore(() => ({featureFlags: {} as Record<string, boolean>})),
        useFeatureFlagsStore: () => (featureFlag: string) => hoisted.storeState.flags[featureFlag] ?? false,
    };
});

vi.mock('react-router-dom', () => ({
    useLocation: () => ({pathname: hoisted.storeState.pathname}),
}));

const {featureFlagsStore} = await import('@/shared/stores/useFeatureFlagsStore');

beforeEach(() => {
    hoisted.storeState.application = {edition: 'CE'};
    hoisted.storeState.assetFileEnabled = false;
    hoisted.storeState.currentType = undefined;
    hoisted.storeState.flags = {};
    hoisted.storeState.knowledgeBaseEnabled = false;
    hoisted.storeState.localFeatureFlags = {};
    hoisted.storeState.pathname = '/automation';

    featureFlagsStore.setState({featureFlags: {}});
    useNewLayoutStore.setState({enabled: false, optedOut: false});
});

describe('useCommandContext', () => {
    it('keeps reference equality across a rerender when its inputs are unchanged', () => {
        const {rerender, result} = renderHook(() => useCommandContext());

        const first = result.current;

        rerender();

        expect(result.current).toBe(first);
        expect(result.current.isFeatureEnabled).toBe(first.isFeatureEnabled);
    });

    it('produces a new context when pathname changes', () => {
        const {rerender, result} = renderHook(() => useCommandContext());

        const first = result.current;

        hoisted.storeState.pathname = '/embedded';
        rerender();

        expect(result.current).not.toBe(first);
        expect(result.current.pathname).toBe('/embedded');
    });

    it('produces a new context when a feature flag resolves, so commands are evaluated again', () => {
        const {result} = renderHook(() => useCommandContext());

        const first = result.current;

        act(() => {
            featureFlagsStore.setState({featureFlags: {'ff-1': true}});
        });

        expect(result.current).not.toBe(first);
    });

    it('reports the new layout as enabled when the user turned it on', () => {
        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: false}});

        const {result} = renderHook(() => useCommandContext());

        expect(result.current.isFeatureEnabled(NEW_LAYOUT_FEATURE_FLAG)).toBe(false);

        act(() => useNewLayoutStore.setState({enabled: true}));

        expect(result.current.isFeatureEnabled(NEW_LAYOUT_FEATURE_FLAG)).toBe(true);
    });

    it('reports the new layout as disabled when the user switched back to the old one', () => {
        hoisted.storeState.localFeatureFlags = {[NEW_LAYOUT_FEATURE_FLAG]: true};

        const {result} = renderHook(() => useCommandContext());

        expect(result.current.isFeatureEnabled(NEW_LAYOUT_FEATURE_FLAG)).toBe(true);

        act(() => useNewLayoutStore.getState().setEnabled(false));

        expect(result.current.isFeatureEnabled(NEW_LAYOUT_FEATURE_FLAG)).toBe(false);
    });

    it('exposes feature flags through a stable accessor that reads live state', () => {
        const {rerender, result} = renderHook(() => useCommandContext());

        const accessor = result.current.isFeatureEnabled;

        expect(accessor('ff-1')).toBe(false);

        hoisted.storeState.flags = {'ff-1': true};
        rerender();

        expect(result.current.isFeatureEnabled).toBe(accessor);
        expect(accessor('ff-1')).toBe(true);
    });

    it('takes the platform mode from the URL before the stored mode', () => {
        hoisted.storeState.currentType = PlatformType.AUTOMATION;
        hoisted.storeState.pathname = '/embedded/integrations';

        const {result} = renderHook(() => useCommandContext());

        expect(result.current.platformMode).toBe(PlatformType.EMBEDDED);
    });

    it('falls back to the stored platform mode outside the mode paths', () => {
        hoisted.storeState.currentType = PlatformType.EMBEDDED;
        hoisted.storeState.pathname = '/settings';

        const {result} = renderHook(() => useCommandContext());

        expect(result.current.platformMode).toBe(PlatformType.EMBEDDED);
    });

    it('exposes whether files are enabled', () => {
        hoisted.storeState.assetFileEnabled = true;

        const {result} = renderHook(() => useCommandContext());

        expect(result.current.assetFileEnabled).toBe(true);
    });

    it('exposes whether the knowledge base is enabled', () => {
        hoisted.storeState.knowledgeBaseEnabled = true;

        const {result} = renderHook(() => useCommandContext());

        expect(result.current.knowledgeBaseEnabled).toBe(true);
    });
});

import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {type CommandContextI} from '@/shared/command-bar/types';
import {resolvePlatformMode} from '@/shared/navigation/platformMode';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {featureFlagsStore, useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {useCallback, useMemo, useRef} from 'react';
import {useLocation} from 'react-router-dom';
import {useStore} from 'zustand';

export function useCommandContext(): CommandContextI {
    const featureFlagsRef = useRef<((featureFlag: string) => boolean) | undefined>(undefined);

    const assetFileEnabled = useApplicationInfoStore((state) => state.assetFile.enabled);
    const currentType = usePlatformTypeStore((state) => state.currentType);
    const edition = useApplicationInfoStore((state) => state.application?.edition);
    const knowledgeBaseEnabled = useApplicationInfoStore((state) => state.ai.knowledgeBase.enabled);
    const localFeatureFlags = useApplicationInfoStore((state) => state.featureFlags);
    const resolvedFeatureFlags = useStore(featureFlagsStore, (state) => state.featureFlags);
    const newLayoutEnabled = useNewLayoutStore((state) => state.enabled);
    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const featureFlags = useFeatureFlagsStore();

    const {pathname} = useLocation();

    featureFlagsRef.current = featureFlags;

    const isFeatureEnabled = useCallback(
        (featureFlag: string) =>
            (newLayoutEnabled && featureFlag === NEW_LAYOUT_FEATURE_FLAG) ||
            (localFeatureFlags[featureFlag] ??
                resolvedFeatureFlags[featureFlag] ??
                featureFlagsRef.current!(featureFlag)),
        [localFeatureFlags, newLayoutEnabled, resolvedFeatureFlags]
    );

    const platformMode = resolvePlatformMode(pathname, currentType);

    return useMemo(
        () => ({
            assetFileEnabled,
            edition,
            environmentId,
            isFeatureEnabled,
            knowledgeBaseEnabled,
            pathname,
            platformMode,
            workspaceId,
        }),
        [
            assetFileEnabled,
            edition,
            environmentId,
            isFeatureEnabled,
            knowledgeBaseEnabled,
            pathname,
            platformMode,
            workspaceId,
        ]
    );
}

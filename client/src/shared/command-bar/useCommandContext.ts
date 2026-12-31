import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {type CommandContextI} from '@/shared/command-bar/types';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {resolvePlatformMode} from '@/shared/navigation/platformMode';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {featureFlagsStore, useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {applyNewLayoutChoice, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {useCallback, useMemo, useRef} from 'react';
import {useLocation} from 'react-router-dom';
import {useStore} from 'zustand';
import {useShallow} from 'zustand/react/shallow';

export function useCommandContext(): CommandContextI {
    const featureFlagsRef = useRef<((featureFlag: string) => boolean) | undefined>(undefined);

    const assetFileEnabled = useApplicationInfoStore((state) => state.assetFile.enabled);
    const currentType = usePlatformTypeStore((state) => state.currentType);
    const edition = useApplicationInfoStore((state) => state.application?.edition);
    const knowledgeBaseEnabled = useApplicationInfoStore((state) => state.ai.knowledgeBase.enabled);
    const localFeatureFlags = useApplicationInfoStore((state) => state.featureFlags);
    const resolvedFeatureFlags = useStore(featureFlagsStore, (state) => state.featureFlags);
    const newLayoutChoice = useNewLayoutStore(
        useShallow((state) => ({enabled: state.enabled, optedOut: state.optedOut}))
    );
    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const featureFlags = useFeatureFlagsStore();
    const tenantAdmin = useIsTenantAdmin();

    const {pathname} = useLocation();

    featureFlagsRef.current = featureFlags;

    const isFeatureEnabled = useCallback(
        (featureFlag: string) =>
            applyNewLayoutChoice(
                featureFlag,
                localFeatureFlags[featureFlag] ??
                    resolvedFeatureFlags[featureFlag] ??
                    featureFlagsRef.current!(featureFlag),
                newLayoutChoice
            ),
        [localFeatureFlags, newLayoutChoice, resolvedFeatureFlags]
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
            tenantAdmin,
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
            tenantAdmin,
            workspaceId,
        ]
    );
}

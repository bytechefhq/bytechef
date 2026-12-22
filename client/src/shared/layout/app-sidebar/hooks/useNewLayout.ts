import {toOriginalPath} from '@/shared/navigation/originalPath';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {useLocation, useNavigate} from 'react-router-dom';
import {useStore} from 'zustand';
import {useShallow} from 'zustand/react/shallow';

const useNewLayout = () => {
    const {cardDismissed, enabled, setCardDismissed, setEnabled} = useNewLayoutStore(
        useShallow((state) => ({
            cardDismissed: state.cardDismissed,
            enabled: state.enabled,
            setCardDismissed: state.setCardDismissed,
            setEnabled: state.setEnabled,
        }))
    );
    const localFeatureFlag = useApplicationInfoStore((state) => state.featureFlags[NEW_LAYOUT_FEATURE_FLAG]);
    const resolvedFeatureFlag = useStore(featureFlagsStore, (state) => state.featureFlags[NEW_LAYOUT_FEATURE_FLAG]);

    const {pathname, search, state: locationState} = useLocation();

    const navigate = useNavigate();

    const offByDefault = (localFeatureFlag ?? resolvedFeatureFlag) === false;

    const disable = () => {
        setEnabled(false);

        const originalPath = toOriginalPath(pathname);

        if (originalPath !== pathname) {
            void navigate({pathname: originalPath, search}, {replace: true, state: locationState});
        }
    };

    return {
        canDisable: offByDefault && enabled,
        disable,
        dismissCard: () => setCardDismissed(true),
        enable: () => setEnabled(true),
        showCard: offByDefault && !enabled && !cardDismissed,
    };
};

export default useNewLayout;

import {toOriginalPath} from '@/shared/navigation/originalPath';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, applyNewLayoutChoice, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {useLocation, useNavigate} from 'react-router-dom';
import {useStore} from 'zustand';
import {useShallow} from 'zustand/react/shallow';

const useNewLayout = () => {
    const {
        cardDismissed,
        enabled,
        optedOut,
        setCardDismissed,
        setEnabled,
        setSwitchBackCardDismissed,
        switchBackCardDismissed,
    } = useNewLayoutStore(
        useShallow((state) => ({
            cardDismissed: state.cardDismissed,
            enabled: state.enabled,
            optedOut: state.optedOut,
            setCardDismissed: state.setCardDismissed,
            setEnabled: state.setEnabled,
            setSwitchBackCardDismissed: state.setSwitchBackCardDismissed,
            switchBackCardDismissed: state.switchBackCardDismissed,
        }))
    );
    const localFeatureFlag = useApplicationInfoStore((state) => state.featureFlags[NEW_LAYOUT_FEATURE_FLAG]);
    const resolvedFeatureFlag = useStore(featureFlagsStore, (state) => state.featureFlags[NEW_LAYOUT_FEATURE_FLAG]);

    const {pathname, search, state: locationState} = useLocation();

    const navigate = useNavigate();

    const enabledByDefault = localFeatureFlag ?? resolvedFeatureFlag;

    const active = applyNewLayoutChoice(NEW_LAYOUT_FEATURE_FLAG, !!enabledByDefault, {enabled, optedOut});

    const inactive = !active && enabledByDefault !== undefined;

    const disable = () => {
        setEnabled(false);

        const originalPath = toOriginalPath(pathname);

        if (originalPath !== pathname) {
            void navigate({pathname: originalPath, search}, {replace: true, state: locationState});
        }
    };

    return {
        canDisable: active,
        canEnable: inactive,
        disable,
        dismissCard: () => setCardDismissed(true),
        dismissSwitchBackCard: () => setSwitchBackCardDismissed(true),
        enable: () => setEnabled(true),
        showCard: inactive && !cardDismissed,
        showSwitchBackCard: active && !switchBackCardDismissed,
    };
};

export default useNewLayout;

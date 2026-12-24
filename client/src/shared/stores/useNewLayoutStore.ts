import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

export const NEW_LAYOUT_FEATURE_FLAG = 'ff-7980';

interface NewLayoutChoiceI {
    enabled: boolean;
    optedOut: boolean;
}

interface NewLayoutStateI extends NewLayoutChoiceI {
    cardDismissed: boolean;
    setCardDismissed: (cardDismissed: boolean) => void;
    setEnabled: (enabled: boolean) => void;
    setSwitchBackCardDismissed: (switchBackCardDismissed: boolean) => void;
    switchBackCardDismissed: boolean;
}

export const applyNewLayoutChoice = (
    featureFlag: string,
    enabledByDefault: boolean,
    {enabled, optedOut}: NewLayoutChoiceI
): boolean => {
    if (featureFlag !== NEW_LAYOUT_FEATURE_FLAG) {
        return enabledByDefault;
    }

    return enabled || (enabledByDefault && !optedOut);
};

export const useNewLayoutStore = create<NewLayoutStateI>()(
    devtools(
        persist(
            (set) => ({
                cardDismissed: false,
                enabled: false,
                optedOut: false,

                setCardDismissed: (cardDismissed) => set({cardDismissed}),
                setEnabled: (enabled) => set({enabled, optedOut: !enabled}),
                setSwitchBackCardDismissed: (switchBackCardDismissed) => set({switchBackCardDismissed}),
                switchBackCardDismissed: false,
            }),
            {
                name: 'bytechef.new-layout',
            }
        )
    )
);

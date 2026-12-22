import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

export const NEW_LAYOUT_FEATURE_FLAG = 'ff-7980';

interface NewLayoutStateI {
    cardDismissed: boolean;
    enabled: boolean;
    setCardDismissed: (cardDismissed: boolean) => void;
    setEnabled: (enabled: boolean) => void;
}

export const useNewLayoutStore = create<NewLayoutStateI>()(
    devtools(
        persist(
            (set) => ({
                cardDismissed: false,
                enabled: false,

                setCardDismissed: (cardDismissed) => set({cardDismissed}),
                setEnabled: (enabled) => set({enabled}),
            }),
            {
                name: 'bytechef.new-layout',
            }
        )
    )
);

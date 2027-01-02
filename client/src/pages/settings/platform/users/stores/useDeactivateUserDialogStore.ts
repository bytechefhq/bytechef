import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface DeactivateUserDialogStateI {
    clearLoginToDeactivate: () => void;
    loginToDeactivate: string | null;
    setLoginToDeactivate: (login: string | null) => void;
}

export const useDeactivateUserDialogStore = create<DeactivateUserDialogStateI>()(
    devtools(
        (set) => ({
            clearLoginToDeactivate: () => {
                set(() => ({
                    loginToDeactivate: null,
                }));
            },

            loginToDeactivate: null,

            setLoginToDeactivate: (login: string | null) => {
                set(() => ({
                    loginToDeactivate: login,
                }));
            },
        }),
        {
            name: 'bytechef.deactivate-user-dialog',
        }
    )
);

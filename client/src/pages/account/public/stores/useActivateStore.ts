import {getXsrfToken} from '@/shared/util/cookie-utils';

/* eslint-disable sort-keys */

import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export interface ActivateI {
    activationErrorMessage: string;
    activationSuccess: boolean;
    activationFailure: boolean;
    loading: boolean;

    activate: (key: string | null) => void;
}

const ACTIVATION_KEY_NOT_FOUND_MESSAGE = 'This link is no longer valid. If you already activated your account, log in.';

const ORGANIZATION_ALREADY_EXISTS_MESSAGE =
    'This ByteChef installation already has an organization. Ask its administrator for an invitation.';

const ACTIVATION_ERROR_MESSAGES = new Map<number, string>([
    [100, ACTIVATION_KEY_NOT_FOUND_MESSAGE],
    [101, ORGANIZATION_ALREADY_EXISTS_MESSAGE],
]);

const getActivationErrorMessage = async (response: Response): Promise<string> => {
    const data = await response.json().catch(() => undefined);

    return data?.entityClass === 'AdminUserDTO' ? (ACTIVATION_ERROR_MESSAGES.get(data.errorKey) ?? '') : '';
};

const fetchActivate = async (key: string | null) => {
    return await fetch(`/api/activate?key=${key}`, {
        headers: {
            'Content-Type': 'application/json',
            'X-XSRF-TOKEN': await getXsrfToken(),
        },
        method: 'GET',
    }).then((response) => response);
};

export const useActivateStore = create<ActivateI>()(
    devtools(
        (set, get) => ({
            activationErrorMessage: '',
            activationSuccess: false,
            activationFailure: false,
            loading: false,

            activate: async (key: string | null) => {
                if (get().loading || get().activationSuccess) {
                    return;
                }

                set((state) => ({
                    ...state,
                    activationErrorMessage: '',
                    activationFailure: false,
                    loading: true,
                }));

                let activationErrorMessage = '';

                try {
                    const response = await fetchActivate(key);

                    if (response.status === 200) {
                        set(() => ({
                            activationSuccess: true,
                            loading: false,
                        }));

                        return;
                    }

                    activationErrorMessage = await getActivationErrorMessage(response);
                } catch {
                    // A network failure rejects the fetch; fall through so the page leaves the loading state.
                }

                set(() => ({
                    activationErrorMessage,
                    activationFailure: true,
                    loading: false,
                }));
            },
        }),
        {
            name: 'activate',
        }
    )
);

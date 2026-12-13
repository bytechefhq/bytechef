import useConnectedUserSheetStore from '@/ee/pages/embedded/connected-users/stores/useConnectedUserSheetStore';
import {useEffect} from 'react';
import {useSearchParams} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

export const CONNECTED_USER_ID_PARAM_NAME = 'connectedUserId';

export const useConnectedUserArrival = () => {
    const [searchParams, setSearchParams] = useSearchParams();

    const {setConnectedUserId, setConnectedUserSheetOpen} = useConnectedUserSheetStore(
        useShallow((state) => ({
            setConnectedUserId: state.setConnectedUserId,
            setConnectedUserSheetOpen: state.setConnectedUserSheetOpen,
        }))
    );

    const requestedConnectedUserId = Number(searchParams.get(CONNECTED_USER_ID_PARAM_NAME));

    useEffect(() => {
        if (!Number.isInteger(requestedConnectedUserId) || requestedConnectedUserId <= 0) {
            return;
        }

        setSearchParams(
            (previousSearchParams) => {
                const remainingSearchParams = new URLSearchParams(previousSearchParams);

                remainingSearchParams.delete(CONNECTED_USER_ID_PARAM_NAME);

                return remainingSearchParams;
            },
            {replace: true}
        );

        setConnectedUserId(requestedConnectedUserId);
        setConnectedUserSheetOpen(true);
    }, [requestedConnectedUserId, setConnectedUserId, setConnectedUserSheetOpen, setSearchParams]);
};

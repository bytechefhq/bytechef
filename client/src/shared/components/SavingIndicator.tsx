import LoadingIndicator from '@/shared/components/LoadingIndicator';
import {onlineManager, useIsMutating} from '@tanstack/react-query';
import {useSyncExternalStore} from 'react';

const getOnlineStatus = () => onlineManager.isOnline();

const subscribeToOnlineStatus = (onOnlineStatusChange: () => void) => onlineManager.subscribe(onOnlineStatusChange);

const SavingIndicator = () => {
    const isOnline = useSyncExternalStore(subscribeToOnlineStatus, getOnlineStatus);
    const isSaving = useIsMutating();

    if (isOnline && isSaving === 0) {
        return null;
    }

    return <LoadingIndicator className="shrink-0" isFetching={isSaving} isOnline={isOnline} showLabel />;
};

export default SavingIndicator;

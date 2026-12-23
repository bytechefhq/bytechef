import {
    ByteChefAppPublishSourceStateI,
    toPublishSourceRevision,
} from '@/pages/automation/apps/hooks/useByteChefAppPublishSources';
import {useCallback, useState} from 'react';

interface ShownSourceI {
    confirmed: boolean;
    revision: string;
}

const getRevision = (sourceStates: Map<string, ByteChefAppPublishSourceStateI>, appId: string) => {
    const publishSource = sourceStates.get(appId)?.publishSource;

    return publishSource && toPublishSourceRevision(publishSource);
};

const useShownPublishSources = (sourceStates: Map<string, ByteChefAppPublishSourceStateI>) => {
    const [failedAppIds, setFailedAppIds] = useState<string[]>([]);
    const [selectedAppId, setSelectedAppId] = useState<string | null | undefined>();
    const [shownSources, setShownSources] = useState<Record<string, ShownSourceI>>({});

    const currentEntries = Object.entries(shownSources).filter(
        ([appId, {revision}]) => getRevision(sourceStates, appId) === revision
    );

    if (currentEntries.length < Object.keys(shownSources).length) {
        setShownSources(Object.fromEntries(currentEntries));
    }

    const shownEntries = currentEntries.filter(([appId]) => !failedAppIds.includes(appId));

    const [firstAppId] = sourceStates.keys();

    const selectionValid = selectedAppId === null || (selectedAppId !== undefined && sourceStates.has(selectedAppId));

    const openAppId = sourceStates.size > 1 && selectionValid ? (selectedAppId ?? undefined) : firstAppId;

    const handleShown = (appId: string) => {
        const revision = getRevision(sourceStates, appId);

        if (revision === undefined) {
            return;
        }

        setShownSources((previousSources) =>
            previousSources[appId]?.revision === revision
                ? previousSources
                : {...previousSources, [appId]: {confirmed: false, revision}}
        );
    };

    const handleShowFailed = useCallback(
        (appId: string) => setFailedAppIds((previousAppIds) => [...new Set([...previousAppIds, appId])]),
        []
    );

    const handleOpenChange = useCallback((appId: string, open: boolean) => setSelectedAppId(open ? appId : null), []);

    const handleConfirmedChange = (appId: string, confirmed: boolean) => {
        const revision = getRevision(sourceStates, appId);

        setShownSources((previousSources) =>
            previousSources[appId] && previousSources[appId].revision === revision
                ? {...previousSources, [appId]: {...previousSources[appId], confirmed}}
                : previousSources
        );
    };

    const clearConfirmations = () =>
        setShownSources((previousSources) =>
            Object.fromEntries(
                Object.entries(previousSources).map(([appId, shownSource]) => [
                    appId,
                    {...shownSource, confirmed: false},
                ])
            )
        );

    return {
        clearConfirmations,
        confirmedAppIds: shownEntries.filter(([, {confirmed}]) => confirmed).map(([appId]) => appId),
        failedAppIds,
        onConfirmedChange: handleConfirmedChange,
        onOpenChange: handleOpenChange,
        onShowFailed: handleShowFailed,
        onShown: handleShown,
        openAppId,
        shownAppIds: shownEntries.map(([appId]) => appId),
    };
};

export default useShownPublishSources;

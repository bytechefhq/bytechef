import {useEffect, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';

export const LIST_ARRIVAL_HIGHLIGHT_MS = 1600;

export const LIST_ARRIVAL_ATTRIBUTE = 'data-list-arrival';

export const LIST_ROW_ARRIVED_CLASS_NAME = 'bg-surface-brand-secondary';

interface ArrivalI {
    id: string;
}

interface UseListArrivalPropsI {
    itemIds: Array<number | string | undefined> | undefined;
    itemName: string;
    onArrive?: (id: string) => void;
    paramName: string;
}

export const useListArrival = ({itemIds, itemName, onArrive, paramName}: UseListArrivalPropsI) => {
    const [arrival, setArrival] = useState<ArrivalI>();

    const onArriveRef = useRef(onArrive);

    const [searchParams, setSearchParams] = useSearchParams();

    onArriveRef.current = onArrive;

    const requestedId = searchParams.get(paramName);

    useEffect(() => {
        if (!requestedId || !itemIds) {
            return;
        }

        setSearchParams(
            (previousSearchParams) => {
                const remainingSearchParams = new URLSearchParams(previousSearchParams);

                remainingSearchParams.delete(paramName);

                return remainingSearchParams;
            },
            {replace: true}
        );

        if (itemIds.some((itemId) => itemId !== undefined && String(itemId) === requestedId)) {
            setArrival({id: requestedId});

            onArriveRef.current?.(requestedId);
        } else {
            toast(`The ${itemName} is not in this list. It may belong to another environment.`);
        }
    }, [itemIds, itemName, paramName, requestedId, setSearchParams]);

    useEffect(() => {
        if (!arrival) {
            return;
        }

        const prefersReducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;

        const scrollFrame = requestAnimationFrame(() =>
            document
                .querySelector(`[${LIST_ARRIVAL_ATTRIBUTE}]`)
                ?.scrollIntoView?.({behavior: prefersReducedMotion ? 'auto' : 'smooth', block: 'start'})
        );

        const fadeTimeout = setTimeout(() => setArrival(undefined), LIST_ARRIVAL_HIGHLIGHT_MS);

        return () => {
            cancelAnimationFrame(scrollFrame);
            clearTimeout(fadeTimeout);
        };
    }, [arrival]);

    return {arrivedId: arrival?.id};
};

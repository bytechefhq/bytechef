import {type CommandChildrenI, type CommandType} from '@/shared/command-bar/types';
import {useEffect, useState} from 'react';
import {useDebounce} from 'use-debounce';

export const DEFAULT_MIN_QUERY_LENGTH = 2;

const RESOLVE_DEBOUNCE_MS = 300;

interface ResolutionI {
    children: CommandChildrenI | undefined;
    failed: boolean;
    query: string;
    results: CommandType[];
}

interface ResolvedChildrenI {
    children: CommandType[];
    failed: boolean;
    isBelowMinimum: boolean;
    isLoading: boolean;
    minQueryLength: number;
    resolvedQuery?: string;
}

const INITIAL_RESOLUTION: ResolutionI = {children: undefined, failed: false, query: '', results: []};

export function useResolvedChildren(children: CommandChildrenI | undefined, query: string): ResolvedChildrenI {
    const [resolution, setResolution] = useState<ResolutionI>(INITIAL_RESOLUTION);

    const [debouncedQuery] = useDebounce(query, RESOLVE_DEBOUNCE_MS);

    const effectiveQuery = query === '' ? '' : debouncedQuery;

    const minQueryLength = children?.minQueryLength ?? DEFAULT_MIN_QUERY_LENGTH;
    const isBelowMinimum = !children || effectiveQuery.length < minQueryLength;
    const isSameChildren = resolution.children === children;
    const isCurrent = isSameChildren && resolution.query === effectiveQuery;

    useEffect(() => {
        if (!children || isBelowMinimum) {
            return;
        }

        const abortController = new AbortController();

        children
            .resolve(effectiveQuery, abortController.signal)
            .then((results) => {
                if (!abortController.signal.aborted) {
                    setResolution({children, failed: false, query: effectiveQuery, results});
                }
            })
            .catch((error: unknown) => {
                if (!abortController.signal.aborted) {
                    console.error(`Command search failed for query "${effectiveQuery}".`, error);

                    setResolution({children, failed: true, query: effectiveQuery, results: []});
                }
            });

        return () => abortController.abort();
    }, [children, effectiveQuery, isBelowMinimum]);

    return {
        children: isBelowMinimum || !isSameChildren ? [] : resolution.results,
        failed: !isBelowMinimum && isCurrent && resolution.failed,
        isBelowMinimum,
        isLoading: !isBelowMinimum && !isCurrent,
        minQueryLength,
        resolvedQuery: isSameChildren ? resolution.query : undefined,
    };
}

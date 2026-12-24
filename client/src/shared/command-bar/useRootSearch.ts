import {type CommandChildrenI, type CommandContextI, type CommandSourceI} from '@/shared/command-bar/types';
import {DEFAULT_MIN_QUERY_LENGTH} from '@/shared/command-bar/useResolvedChildren';
import {useMemo} from 'react';

export const ROOT_SEARCH_RESULT_LIMIT = 100;

export function useRootSearch(sources: CommandSourceI[], context: CommandContextI): CommandChildrenI {
    return useMemo(
        () => ({
            minQueryLength: DEFAULT_MIN_QUERY_LENGTH,
            placeholder: 'Type a command or search...',
            resolve: async (query: string, signal: AbortSignal) => {
                const trimmedQuery = query.trim();

                if (trimmedQuery.length < DEFAULT_MIN_QUERY_LENGTH) {
                    return [];
                }

                const results = await Promise.all(
                    sources.map((source) => source.search?.(trimmedQuery, signal, context) ?? [])
                );

                return results.flat();
            },
        }),
        [context, sources]
    );
}

import {useCallback} from 'react';
import {useSearchParams} from 'react-router-dom';

import {shouldAnimateList} from './listViewTransition';

export const useListSearchParams = (maxRowCount: number) => {
    const [searchParams, setSearchParams] = useSearchParams();

    const updateListSearchParams = useCallback(
        (updates: Record<string, string | undefined>) => {
            setSearchParams(
                (previousSearchParams) => {
                    const nextSearchParams = new URLSearchParams(previousSearchParams);

                    Object.entries(updates).forEach(([key, value]) => {
                        if (value === undefined) {
                            nextSearchParams.delete(key);
                        } else {
                            nextSearchParams.set(key, value);
                        }
                    });

                    return nextSearchParams;
                },
                {replace: true, viewTransition: shouldAnimateList(maxRowCount)}
            );
        },
        [maxRowCount, setSearchParams]
    );

    return {searchParams, updateListSearchParams};
};

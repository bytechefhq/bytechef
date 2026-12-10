import {useCallback} from 'react';
import {useSearchParams} from 'react-router-dom';

const CATEGORY_PARAM = 'category';
const QUERY_PARAM = 'q';

/**
 * Template gallery filters live in the URL, so the controls always show the filter the results use, Back from a
 * template restores it, a filtered view can be shared, and the project and workflow galleries never leak filters into
 * each other.
 */
export const useTemplatesFilters = () => {
    const [searchParams, setSearchParams] = useSearchParams();

    const category = searchParams.get(CATEGORY_PARAM) || undefined;
    const query = searchParams.get(QUERY_PARAM) || undefined;

    const setParam = useCallback(
        (name: string, value?: string) => {
            setSearchParams(
                (previousSearchParams) => {
                    const nextSearchParams = new URLSearchParams(previousSearchParams);

                    if (value) {
                        nextSearchParams.set(name, value);
                    } else {
                        nextSearchParams.delete(name);
                    }

                    return nextSearchParams;
                },
                {replace: true}
            );
        },
        [setSearchParams]
    );

    const setCategory = useCallback((value?: string) => setParam(CATEGORY_PARAM, value), [setParam]);

    const setQuery = useCallback((value?: string) => setParam(QUERY_PARAM, value), [setParam]);

    return {category, query, setCategory, setQuery};
};

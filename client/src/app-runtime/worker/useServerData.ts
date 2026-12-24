import {useCallback, useEffect, useRef, useState} from 'react';

import {reportError} from './errors';
import {getAcknowledgedSequence} from './operationQueue';
import {registerTableLoad} from './tableWrites';

interface ServerStateI {
    error: Error | null;
    isLoading: boolean;
}

interface ServerDataPropsI<OptionsType extends object, StateType extends ServerStateI> {
    hookName: string;
    initialState: StateType;
    key: string;
    load: (key: string, options: OptionsType) => Promise<Omit<StateType, keyof ServerStateI>>;
    options: OptionsType;
}

const MAXIMUM_QUICK_RELOADS = 10;
const QUICK_RELOAD_TIME = 1000;
const SLOW_RELOAD_INTERVAL = 2000;

export function useServerData<OptionsType extends object, StateType extends ServerStateI>({
    hookName,
    initialState,
    key,
    load,
    options,
}: ServerDataPropsI<OptionsType, StateType>) {
    const [keyedState, setKeyedState] = useState({key, state: initialState});

    const lastLoadRef = useRef({quickReloads: 0, selection: '', sequence: 0, startedAt: -Infinity});
    const latestRequestRef = useRef(0);
    const loadRef = useRef<(() => Promise<void>) | null>(null);

    const selection = JSON.stringify([key, {...options, limit: undefined, offset: undefined}]);
    const serializedOptions = JSON.stringify(options);

    const loadState = useCallback(async () => {
        const request = ++latestRequestRef.current;

        lastLoadRef.current.startedAt = performance.now();

        const updateState = (getNextState: (previousState: StateType) => StateType) => {
            if (request === latestRequestRef.current) {
                setKeyedState((previous) => ({
                    key,
                    state: getNextState(previous.key === key ? previous.state : initialState),
                }));
            }
        };

        try {
            const data = await load(key, JSON.parse(serializedOptions));

            updateState((previousState) => ({...previousState, ...data, error: null, isLoading: false}));
        } catch (error) {
            updateState((previousState) => ({...previousState, error: error as Error, isLoading: false}));
        }
    }, [initialState, key, load, serializedOptions]);

    const reload = useCallback(async () => {
        await loadRef.current?.();
    }, []);

    useEffect(() => registerTableLoad(key, reload), [key, reload]);

    useEffect(() => {
        const lastLoad = lastLoadRef.current;

        const sequence = getAcknowledgedSequence();
        const passedTime = performance.now() - lastLoad.startedAt;

        const isSlowedDown = lastLoad.quickReloads > MAXIMUM_QUICK_RELOADS;

        const isQuickReload =
            selection !== lastLoad.selection &&
            sequence === lastLoad.sequence &&
            passedTime < (isSlowedDown ? SLOW_RELOAD_INTERVAL : QUICK_RELOAD_TIME);

        lastLoad.quickReloads = isQuickReload ? lastLoad.quickReloads + 1 : 0;
        lastLoad.selection = selection;
        lastLoad.sequence = sequence;

        loadRef.current = loadState;

        let timeoutId: ReturnType<typeof setTimeout> | undefined;

        if (lastLoad.quickReloads > MAXIMUM_QUICK_RELOADS) {
            reportError(
                new Error(
                    `${hookName}('${key}') gets different options on every render, so it loads its rows again and again. ` +
                        'Keep values such as new Date() in state or useMemo.'
                ),
                'render'
            );

            timeoutId = setTimeout(() => void loadState(), SLOW_RELOAD_INTERVAL - passedTime);
        } else {
            void loadState();
        }

        return () => {
            clearTimeout(timeoutId);

            loadRef.current = null;
        };
    }, [hookName, key, loadState, selection]);

    return {reload, state: keyedState.key === key ? keyedState.state : initialState};
}

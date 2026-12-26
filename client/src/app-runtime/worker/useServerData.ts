import {useCallback, useEffect, useState} from 'react';

import {reportError} from './errors';
import {getAcknowledgedSequence} from './operationQueue';
import {registerTableLoad} from './tableWrites';

type ReplacerType = (name: string, value: unknown) => unknown;

interface ServerStateI {
    error: Error | null;
    isLoading: boolean;
}

interface KeyedStateI<StateType> {
    key: string;
    selection?: string;
    state: StateType;
}

interface ServerDataPropsI<OptionsType extends object, StateType extends ServerStateI> {
    hookName: string;
    initialState: StateType;
    isOneAtATime?: boolean;
    key: string;
    load: (key: string, options: OptionsType) => Promise<Omit<StateType, keyof ServerStateI>>;
    options: OptionsType;
    replacer?: ReplacerType;
}

interface SelectedLoadI {
    key: string;
    selection: string | undefined;
    send: (isWanted: () => boolean) => Promise<void>;
}

const MAXIMUM_QUICK_RELOADS = 10;
const QUICK_RELOAD_TIME = 1000;
const QUICK_RELOAD_TIME_AFTER_ANSWER = 500;
const SLOW_RELOAD_INTERVAL = 2000;

export function useServerData<OptionsType extends object, StateType extends ServerStateI>({
    hookName,
    initialState,
    isOneAtATime = false,
    key,
    load,
    options,
    replacer,
}: ServerDataPropsI<OptionsType, StateType>) {
    const [keyedState, setKeyedState] = useState<KeyedStateI<StateType>>({key, state: initialState});
    const [loader] = useState(() => createLoader(hookName, isOneAtATime));

    const selection = serialize([key, {...options, limit: undefined, offset: undefined}], replacer);
    const serializedOptions = serialize(options, replacer);

    const send = useCallback(
        async (isWanted: () => boolean) => {
            const updateState = (getNextState: (previousState: StateType) => StateType) => {
                if (isWanted()) {
                    setKeyedState((previous) => ({
                        key,
                        selection,
                        state: getNextState(previous.key === key ? previous.state : initialState),
                    }));
                }
            };

            try {
                checkTableName(hookName, key);

                const data = await load(key, readOptions<OptionsType>(hookName, key, serializedOptions));

                updateState((previousState) => ({...previousState, ...data, error: null, isLoading: false}));
            } catch (error) {
                updateState((previousState) => ({...previousState, error: error as Error, isLoading: false}));
            }
        },
        [hookName, initialState, key, load, selection, serializedOptions]
    );

    useEffect(() => {
        const unregister = registerTableLoad(key, loader.reload, {isAwaited: !isOneAtATime});

        return () => {
            unregister();

            loader.forget();
        };
    }, [isOneAtATime, key, loader]);

    useEffect(() => loader.select({key, selection, send}), [key, loader, selection, send]);

    const state = keyedState.key === key ? keyedState.state : initialState;

    const isOfOtherSelection = isOneAtATime && keyedState.selection !== selection;

    return {reload: loader.reload, state: isOfOtherSelection ? {...state, error: null, isLoading: true} : state};
}

export function checkTableName(hookName: string, key: string) {
    if (key.trim() === '') {
        throw new Error(`${hookName} needs the name of a table first, such as ${hookName}('requests').`);
    }
}

export function readOptions<OptionsType>(hookName: string, key: string, serializedOptions?: string): OptionsType {
    if (serializedOptions === undefined) {
        throw new Error(
            `The options of ${hookName}('${key}') cannot be read. Options hold plain values only: text, numbers, ` +
                'true, false, null and dates.'
        );
    }

    return JSON.parse(serializedOptions);
}

export function toTableName(key: unknown) {
    return typeof key === 'string' ? key : '';
}

function createLoader(hookName: string, isOneAtATime: boolean) {
    const quickReloadTime = isOneAtATime ? QUICK_RELOAD_TIME_AFTER_ANSWER : QUICK_RELOAD_TIME;

    let endReloads: (() => void)[] = [];
    let isOpen = false;
    let isRemembered = false;
    let lastSelection: string | undefined = '';
    let lastSequence = 0;
    let lastTime = -Infinity;
    let latestRequest = 0;
    let quickReloads = 0;
    let selectedLoad: SelectedLoadI | null = null;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;
    let waitingReloads: (() => void)[] = [];

    const send = async () => {
        const load = selectedLoad;

        if (!load) {
            return;
        }

        const request = ++latestRequest;

        lastTime = performance.now();

        if (!isOneAtATime) {
            await load.send(() => request === latestRequest);

            return;
        }

        clearTimeout(timeoutId);

        endReloads = waitingReloads;
        isOpen = true;
        waitingReloads = [];

        await load.send(() => {
            const isSlowedDown = quickReloads > MAXIMUM_QUICK_RELOADS && getAcknowledgedSequence() === lastSequence;

            return request === latestRequest && (load === selectedLoad || isSlowedDown);
        });

        isOpen = false;
        lastTime = performance.now();

        endReloads.splice(0).forEach((endReload) => endReload());

        if (isRemembered) {
            isRemembered = false;

            start();
        }
    };

    const start = () => {
        if (!selectedLoad) {
            return;
        }

        const {key, selection} = selectedLoad;

        const sequence = getAcknowledgedSequence();
        const passedTime = performance.now() - lastTime;

        const isSlowedDown = quickReloads > MAXIMUM_QUICK_RELOADS;

        const isQuickReload =
            selection !== lastSelection &&
            sequence === lastSequence &&
            passedTime < (isSlowedDown ? SLOW_RELOAD_INTERVAL : quickReloadTime);

        lastSelection = selection;
        lastSequence = sequence;
        quickReloads = isQuickReload ? quickReloads + 1 : 0;

        if (quickReloads <= MAXIMUM_QUICK_RELOADS) {
            void send();

            return;
        }

        reportError(
            new Error(
                `${hookName}('${key}') gets different options on every render, so it loads its rows again and again. ` +
                    'Keep values such as new Date() in state or useMemo.'
            ),
            'render'
        );

        timeoutId = setTimeout(() => void send(), SLOW_RELOAD_INTERVAL - passedTime);
    };

    return {
        forget: () => {
            latestRequest++;

            [...endReloads.splice(0), ...waitingReloads.splice(0)].forEach((endReload) => endReload());
        },
        reload: async () => {
            if (!selectedLoad || !isOneAtATime) {
                return await send();
            }

            const reloaded = new Promise<void>((resolve) => waitingReloads.push(resolve));

            if (isOpen) {
                isRemembered = true;
            } else {
                void send();
            }

            await reloaded;
        },
        select: (load: SelectedLoadI) => {
            selectedLoad = load;

            if (isOpen) {
                isRemembered = true;
            } else {
                start();
            }

            return () => {
                clearTimeout(timeoutId);

                selectedLoad = null;
            };
        },
    };
}

export function serialize(value: unknown, replacer?: ReplacerType) {
    try {
        return JSON.stringify(value, replacer);
    } catch {
        return undefined;
    }
}

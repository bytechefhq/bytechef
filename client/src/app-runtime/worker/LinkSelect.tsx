import {
    type ChangeEvent,
    type KeyboardEvent,
    type MouseEvent,
    type ReactNode,
    useEffect,
    useId,
    useMemo,
    useRef,
    useState,
} from 'react';

import {Button} from './components';
import {cutText} from './cutText';
import {
    type LinkChoicesI,
    type LinkValueI,
    followLinkChoices,
    getLinkLabel,
    isRowId,
    joinSpaces,
    retryLinkChoices,
    toShortLinkLabel,
} from './links';

import type {RowIdType} from './protocol';

export interface LinkSelectProps {
    column: string;
    disabled?: boolean;
    error?: ReactNode;
    hint?: ReactNode;
    label: ReactNode;
    onChange: (id: RowIdType | null, option: LinkValueI | null) => void;
    required?: boolean;
    tableKey: string;
    value: LinkValueI | RowIdType | null;
}

interface ChoicesStateI extends LinkChoicesI {
    hasSearch: boolean;
    knownOptions: ReadonlyMap<string, LinkValueI>;
    leftOption?: LinkValueI;
    search?: string;
}

interface ShownOptionI {
    option: LinkValueI;
    text: string;
}

const INITIAL_CHOICES: ChoicesStateI = {
    error: null,
    hasSearch: false,
    isLoading: true,
    isTruncated: false,
    knownOptions: new Map(),
    options: [],
};
const MAXIMUM_LABEL_LENGTH = 200;
const MAXIMUM_SEARCH_LENGTH = 200;
const SEARCH_DELAY = 300;

export const LinkSelect = (props: LinkSelectProps) => (
    <LinkSelectField {...props} key={JSON.stringify([props.tableKey, props.column])} />
);

const LinkSelectField = ({
    column,
    disabled,
    error,
    hint,
    label,
    onChange,
    required,
    tableKey,
    value,
}: LinkSelectProps) => {
    const [choices, setChoices] = useState(INITIAL_CHOICES);
    const [search, setSearch] = useState('');
    const [searchText, setSearchText] = useState('');

    const isRetryFocusedRef = useRef(false);
    const selectRef = useRef<HTMLSelectElement>(null);

    const id = useId();

    const {hasSearch, knownOptions, leftOption, options} = choices;

    const canRetry = Boolean(choices.error);
    const isLoading = choices.isLoading || choices.search !== search;

    const chosenOption = useMemo(() => toChosenOption(value, knownOptions), [knownOptions, value]);
    const shownOptions = useMemo(
        () => toShownOptions(options, chosenOption, leftOption),
        [chosenOption, leftOption, options]
    );

    const loadError = isLoading ? null : choices.error;

    const handleChange = (event: ChangeEvent<HTMLSelectElement>) => {
        event.stopPropagation();

        const chosenId = event.target.value;

        if (chosenOption && !hasOption(options, chosenOption)) {
            setChoices((previousChoices) => ({
                ...previousChoices,
                knownOptions: new Map(previousChoices.knownOptions).set(String(chosenOption.id), chosenOption),
                leftOption: chosenOption,
            }));
        }

        if (chosenId === '') {
            onChange(null, null);

            return;
        }

        const option = [...options, ...knownOptions.values()].find((candidate) => String(candidate.id) === chosenId);

        if (option) {
            onChange(option.id, option);
        }
    };

    const handleRetryClick = (event: MouseEvent) => {
        event.stopPropagation();

        retryLinkChoices({column, search, tableKey});
    };

    const handleSearchChange = (event: ChangeEvent<HTMLInputElement>) => {
        event.stopPropagation();

        setSearchText(event.target.value);
    };

    const handleEnterKeyDown = (event: KeyboardEvent) => {
        if (event.key === 'Enter') {
            event.stopPropagation();
        }
    };

    useEffect(() => {
        const nextSearch = searchText.trim();

        const timeoutId = nextSearch === search ? undefined : setTimeout(() => setSearch(nextSearch), SEARCH_DELAY);

        return () => clearTimeout(timeoutId);
    }, [search, searchText]);

    useEffect(
        () =>
            followLinkChoices({column, search, tableKey}, (nextChoices) =>
                setChoices((previousChoices) => mergeChoices(previousChoices, nextChoices, search))
            ),
        [column, search, tableKey]
    );

    useEffect(() => {
        if (!canRetry && isRetryFocusedRef.current) {
            isRetryFocusedRef.current = false;

            selectRef.current?.focus();
        }
    }, [canRetry]);

    return (
        <fieldset className="app-field" disabled={disabled}>
            <legend id={`${id}legend`}>{label}</legend>

            {hasSearch && (
                <input
                    aria-describedby={`${id}status`}
                    aria-label="Search"
                    form=""
                    maxLength={MAXIMUM_SEARCH_LENGTH}
                    onChange={handleSearchChange}
                    onKeyDown={handleEnterKeyDown}
                    placeholder="Search"
                    type="search"
                    value={searchText}
                />
            )}

            <select
                aria-describedby={`${id}status ${id}hint ${id}error ${id}loadError`}
                aria-invalid={error ? true : undefined}
                aria-labelledby={`${id}legend`}
                onChange={handleChange}
                ref={selectRef}
                required={required}
                value={chosenOption ? String(chosenOption.id) : ''}
            >
                {!required && <option value="">No entry</option>}

                {required && !chosenOption && (
                    <option disabled hidden value="">
                        Choose…
                    </option>
                )}

                {shownOptions.map(({option, text}) => (
                    <option key={option.id} value={option.id}>
                        {text}
                    </option>
                ))}
            </select>

            <small aria-live="polite" className="app-muted" id={`${id}status`} role="status">
                {isLoading ? 'Loading…' : getStatusText(choices)}
            </small>

            {hint && <small id={`${id}hint`}>{hint}</small>}

            {error && (
                <small className="app-field-error" id={`${id}error`} role="alert">
                    {error}
                </small>
            )}

            {loadError && (
                <small className="app-field-error" id={`${id}loadError`} role="alert">
                    {loadError.message}
                </small>
            )}

            {canRetry && (
                <Button
                    aria-describedby={`${id}legend ${id}loadError`}
                    onBlur={() => {
                        isRetryFocusedRef.current = false;
                    }}
                    onClick={handleRetryClick}
                    onFocus={() => {
                        isRetryFocusedRef.current = true;
                    }}
                    onKeyDown={handleEnterKeyDown}
                    variant="secondary"
                >
                    Try again
                </Button>
            )}
        </fieldset>
    );
};

function findDifference({id, values}: LinkValueI, others: LinkValueI[]) {
    const columns = Object.keys(values).filter((column) => toValueText(values[column]) !== '');

    const column = columns.find((name) =>
        others.every((other) => toValueText(other.values[name]) !== toValueText(values[name]))
    );

    return column === undefined ? String(id) : toValueText(values[column]);
}

function getStatusText({error, isTruncated, options, search}: ChoicesStateI) {
    if (error) {
        return '';
    }

    if (isTruncated) {
        return 'More entries exist. Type to find them.';
    }

    if (options.length === 0) {
        return 'No entries found';
    }

    if (!search) {
        return '';
    }

    return options.length === 1 ? '1 entry found. Choose it from the list.' : `${options.length} entries found`;
}

function hasOption(options: LinkValueI[], {id}: LinkValueI) {
    return options.some((option) => String(option.id) === String(id));
}

function mergeChoices(
    previousChoices: ChoicesStateI,
    {error, isLoading, isTruncated, options}: LinkChoicesI,
    search: string
): ChoicesStateI {
    if (error) {
        return {...previousChoices, error, isLoading, search};
    }

    return {
        error,
        hasSearch: previousChoices.hasSearch || isTruncated,
        isLoading,
        isTruncated,
        knownOptions: new Map([
            ...previousChoices.knownOptions,
            ...options.map((option): [string, LinkValueI] => [String(option.id), option]),
        ]),
        leftOption: undefined,
        options,
        search,
    };
}

function toChosenOption(
    value: LinkSelectProps['value'],
    knownOptions: ReadonlyMap<string, LinkValueI>
): LinkValueI | undefined {
    const link: Partial<LinkValueI> = typeof value === 'object' ? {...value} : {id: value};

    const {id, label, values} = link;

    if (!isRowId(id)) {
        return undefined;
    }

    if (typeof label === 'string') {
        return {id, label, values: values || {}};
    }

    return knownOptions.get(String(id)) || {id, label: getLinkLabel(id), values: {}};
}

function toShownOptions(options: LinkValueI[], chosenOption?: LinkValueI, leftOption?: LinkValueI): ShownOptionI[] {
    let allOptions = options;

    for (const option of [leftOption, chosenOption]) {
        if (option && !hasOption(allOptions, option)) {
            allOptions = [option, ...allOptions];
        }
    }

    const optionsByText = new Map<string, LinkValueI[]>();

    for (const option of allOptions) {
        const text = toShortText(option);

        optionsByText.set(text, [...(optionsByText.get(text) || []), option]);
    }

    return allOptions.map((option) => {
        const text = toShortText(option);

        const others = optionsByText.get(text)!.filter((other) => other !== option);

        return {option, text: others.length > 0 ? `${text} (${findDifference(option, others)})` : text};
    });
}

function toShortText({id, label}: LinkValueI) {
    return toShortLinkLabel(id, label, MAXIMUM_LABEL_LENGTH);
}

function toValueText(value: unknown) {
    return ['boolean', 'number', 'string'].includes(typeof value)
        ? cutText(joinSpaces(String(value)), MAXIMUM_LABEL_LENGTH)
        : '';
}

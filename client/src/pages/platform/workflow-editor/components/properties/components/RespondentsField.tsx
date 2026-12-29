import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import RespondentIdInput from '@/pages/platform/workflow-editor/components/properties/components/RespondentIdInput';
import useRespondentChannels, {
    SlackChannelElementI,
} from '@/pages/platform/workflow-editor/components/properties/hooks/useRespondentChannels';
import {registerPendingSave} from '@/pages/platform/workflow-editor/components/properties/pendingPropertySaves';
import {
    RespondentProblemType,
    RespondentRowI,
    createRespondentRow,
    evaluateRespondentRows,
    getSavedPlace,
    hasImpossibleSavedId,
    isExpressionText,
    isSlackUserId,
    markRespondentRowsSaved,
    mergeRespondentRows,
    restoreRespondentRows,
    toRespondentRow,
} from '@/pages/platform/workflow-editor/components/properties/respondentRows';
import {useWorkflowEditor} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import deleteProperty from '@/pages/platform/workflow-editor/utils/deleteProperty';
import {safeResolvePath} from '@/pages/platform/workflow-editor/utils/encodingUtils';
import saveProperty from '@/pages/platform/workflow-editor/utils/saveProperty';
import {PropertyAllType} from '@/shared/types';
import {PlusIcon, XIcon} from 'lucide-react';
import {useEffect, useId, useMemo, useRef, useState} from 'react';
import isEqual from 'react-fast-compare';
import {useDebouncedCallback} from 'use-debounce';

export const ANYONE_CAN_ANSWER_TEXT = 'Anyone who gets the request can answer.';
export const SAVED_LIST_STAYS_TEXT = 'The saved list stays in use until you enter an expression.';

const WHATSAPP_CHANNEL_LABEL = 'WhatsApp (Meta)';

const IMPOSSIBLE_ID_TEXTS: Record<string, string> = {
    BYTECHEF: 'A ByteChef ID is an email address.',
    DISCORD: 'A Discord ID is a number.',
    MICROSOFT_TEAMS_BOT:
        'A Microsoft Teams Bot ID is an Entra object ID, such as 0ab1c2d3-0000-4000-8000-00000000abcd.',
    TELEGRAM: 'A Telegram ID is a number.',
    WHATSAPP: 'A WhatsApp ID is a phone number that starts with the country code, not with a zero.',
};

const PROBLEM_TEXTS: Record<RespondentProblemType, string> = {
    duplicate: 'Not saved. This person is already in the list.',
    fromAi: 'Not saved. AI cannot choose who can answer.',
    malformed: 'This entry has no known place or no ID, so the step fails. Complete it or remove it.',
    missingId: 'Not saved yet. Enter an ID.',
    missingPlace: 'Not saved yet. Choose a place and enter an ID.',
    unconfirmed: 'Not saved yet. Pick a person, or enter a Slack user ID.',
};

const orListFormat = new Intl.ListFormat('en-GB', {type: 'disjunction'});

interface PlaceOptionI {
    label: string;
    value: string;
}

interface RespondentRowProps {
    channelOwner: string;
    onChange: (changes: Partial<RespondentRowI>, saveNow?: boolean) => void;
    onRemove: () => void;
    placeOptions: Array<PlaceOptionI>;
    placesWithoutChannel: Array<string>;
    position: number;
    problem?: RespondentProblemType;
    row: RespondentRowI;
    slackChannel?: SlackChannelElementI;
}

interface SentListI {
    savedEntries: ReadonlyMap<string, unknown>;
    value: unknown;
}

interface RespondentsFieldProps {
    onHasItemsChange?: (hasItems: boolean) => void;
    path: string;
    property: PropertyAllType;
}

const toEntries = (value: unknown): Array<unknown> => (Array.isArray(value) ? value : []);

const readStoredValue = (parameters: Record<string, unknown> | undefined, path: string): unknown =>
    safeResolvePath(parameters, path);

const getPlaceOptions = (property: PropertyAllType): Array<PlaceOptionI> => {
    const entryProperties: Array<PropertyAllType> =
        (property.items?.[0] as PropertyAllType | undefined)?.properties ?? [];

    const placeProperty = entryProperties.find((entryProperty) => entryProperty.name === 'place');

    return (placeProperty?.options ?? []).map((option) => ({
        label: option.label || String(option.value),
        value: String(option.value),
    }));
};

const getChannelLabel = ({label, value}: PlaceOptionI) => (value === 'WHATSAPP' ? WHATSAPP_CHANNEL_LABEL : label);

const getIdPlaceholder = (place: string, searchable: boolean) => {
    if (place === 'BYTECHEF') {
        return 'Email';
    }

    if (place === 'WHATSAPP') {
        return 'Phone number';
    }

    return searchable ? 'Search people or enter a user ID' : 'User ID';
};

const getSavedEntries = (rows: Array<RespondentRowI>): ReadonlyMap<string, unknown> =>
    new Map(rows.map((row) => [row.key, row.savedEntry]));

const needsConfirmation = (id: string, searchable: boolean) =>
    searchable && !!id.trim() && !isExpressionText(id) && !isSlackUserId(id);

const joinDescriptionIds = (...descriptionIds: Array<string | undefined>) =>
    descriptionIds.filter((descriptionId) => !!descriptionId).join(' ') || undefined;

const RespondentRow = ({
    channelOwner,
    onChange,
    onRemove,
    placeOptions,
    placesWithoutChannel,
    position,
    problem,
    row,
    slackChannel,
}: RespondentRowProps) => {
    const fieldId = useId();

    const {editable, id, name, place, savedEntry} = row;

    const rowSlackChannel = place === 'SLACK' ? slackChannel : undefined;

    const placeOption = placeOptions.find(({value}) => value === place);

    const visiblePlaceOptions = placeOptions.filter(
        ({value}) => !placesWithoutChannel.includes(value) || value === place || value === getSavedPlace(row)
    );

    if (place && !placeOption) {
        visiblePlaceOptions.push({label: place, value: place});
    }

    const problemText =
        problem && problem !== 'malformed' && savedEntry !== undefined
            ? `${PROBLEM_TEXTS[problem]} The previous entry stays in use.`
            : problem && PROBLEM_TEXTS[problem];

    const placeInvalid =
        problem === 'missingPlace' || (problem === 'malformed' && !isExpressionText(place) && !placeOption);

    const channelMissing = editable && !!placeOption && placesWithoutChannel.includes(place);
    const idImpossible = !problem && hasImpossibleSavedId(row);

    const channelWarningId = channelMissing ? `${fieldId}-channel-warning` : undefined;
    const idWarningId = idImpossible ? `${fieldId}-id-warning` : undefined;
    const problemId = problemText ? `${fieldId}-problem` : undefined;

    const removeButton = (
        <Button
            aria-label="Remove person"
            icon={<XIcon />}
            onClick={onRemove}
            size="iconSm"
            type="button"
            variant="ghost"
        />
    );

    return (
        <li>
            <fieldset aria-label={`Person ${position}`} className="space-y-1 border-0">
                {editable ? (
                    <div className="grid grid-cols-[3rem_minmax(0,1fr)_2rem] items-start gap-x-2 gap-y-1">
                        <Label className="h-9" htmlFor={`${fieldId}-place`}>
                            Place
                        </Label>

                        <Select
                            onValueChange={(nextPlace) =>
                                nextPlace &&
                                onChange(
                                    {
                                        id: place ? '' : id,
                                        place: nextPlace,
                                        unconfirmed: needsConfirmation(
                                            place ? '' : id,
                                            nextPlace === 'SLACK' && !!slackChannel
                                        ),
                                    },
                                    true
                                )
                            }
                            value={place}
                        >
                            <SelectTrigger
                                aria-describedby={joinDescriptionIds(
                                    placeInvalid ? problemId : undefined,
                                    channelWarningId
                                )}
                                aria-invalid={placeInvalid}
                                aria-label="Place"
                                className="w-full"
                                id={`${fieldId}-place`}
                            >
                                <SelectValue placeholder="Choose a place" />
                            </SelectTrigger>

                            <SelectContent>
                                {visiblePlaceOptions.map(({label, value}) => (
                                    <SelectItem key={value} value={value}>
                                        {label}
                                    </SelectItem>
                                ))}
                            </SelectContent>
                        </Select>

                        {removeButton}

                        <Label className="h-9" htmlFor={`${fieldId}-id`}>
                            ID
                        </Label>

                        <RespondentIdInput
                            describedBy={joinDescriptionIds(placeInvalid ? undefined : problemId, idWarningId)}
                            inputId={`${fieldId}-id`}
                            invalid={!!problem && !placeInvalid}
                            onChange={(nextId) =>
                                onChange({
                                    id: nextId,
                                    unconfirmed: needsConfirmation(nextId, !!rowSlackChannel),
                                })
                            }
                            onConfirm={() => onChange({unconfirmed: false}, true)}
                            onPick={(pickedId, pickedName) =>
                                onChange({id: pickedId, name: pickedName, unconfirmed: false}, true)
                            }
                            placeholder={getIdPlaceholder(place, !!rowSlackChannel)}
                            slackChannel={rowSlackChannel}
                            unconfirmed={problem === 'unconfirmed'}
                            value={id}
                        />

                        <span />

                        <Label className="h-9" htmlFor={`${fieldId}-name`}>
                            Name
                        </Label>

                        <Input
                            autoComplete="off"
                            id={`${fieldId}-name`}
                            onChange={(event) => onChange({name: event.target.value})}
                            placeholder="Optional"
                            value={name}
                        />
                    </div>
                ) : (
                    <div className="flex items-center justify-between gap-2">
                        <code className="min-w-0 text-xs break-all">
                            {typeof savedEntry === 'string' ? savedEntry : JSON.stringify(savedEntry)}
                        </code>

                        {removeButton}
                    </div>
                )}

                {place === 'BYTECHEF' && (
                    <p className="text-xs text-muted-foreground">Use the email of an existing ByteChef account.</p>
                )}

                {problemText && (
                    <p className="text-xs text-content-warning-primary" id={problemId} role="status">
                        {problemText}
                    </p>
                )}

                {idImpossible && (
                    <p className="text-xs text-content-warning-primary" id={idWarningId} role="status">
                        {IMPOSSIBLE_ID_TEXTS[place]}
                    </p>
                )}

                {channelMissing && (
                    <p className="text-xs text-content-warning-primary" id={channelWarningId} role="status">
                        {`This ${channelOwner} has no ${getChannelLabel(placeOption)} channel, so this person won't be asked. Add one under Channels.`}
                    </p>
                )}
            </fieldset>
        </li>
    );
};

const RespondentsField = ({onHasItemsChange, path, property}: RespondentsFieldProps) => {
    const [initialStoredValue] = useState(() =>
        readStoredValue(useWorkflowNodeDetailsPanelStore.getState().currentNode?.parameters, path)
    );
    const [rows, setRows] = useState<Array<RespondentRowI>>(() => toEntries(initialStoredValue).map(toRespondentRow));
    const [saveFailed, setSaveFailed] = useState(false);

    const committedEntriesRef = useRef<Array<unknown>>(toEntries(initialStoredValue));
    const nodeNameRef = useRef(useWorkflowNodeDetailsPanelStore.getState().currentNode?.workflowNodeName);
    const previousStoredValueRef = useRef<unknown>(initialStoredValue);
    const rowsRef = useRef(rows);
    const sentListsRef = useRef<Array<SentListI>>([]);
    const storedEntriesRef = useRef(getSavedEntries(rows));

    const workflowId = useWorkflowDataStore((state) => state.workflow.id);

    const currentNode = useWorkflowNodeDetailsPanelStore((state) => state.currentNode);

    const {
        deleteClusterElementParameterMutation,
        deleteWorkflowNodeParameterMutation,
        updateClusterElementParameterMutation,
        updateWorkflowNodeParameterMutation,
    } = useWorkflowEditor();

    const {placesWithoutChannel, slackChannel} = useRespondentChannels();

    const parameters = currentNode?.parameters;

    const storedValue = useMemo(() => readStoredValue(parameters, path), [parameters, path]);

    const placeOptions = useMemo(() => getPlaceOptions(property), [property]);

    const places = useMemo(() => placeOptions.map((placeOption) => placeOption.value), [placeOptions]);

    const {entries, problems} = useMemo(() => evaluateRespondentRows(rows, places), [places, rows]);

    const missingPlaceLabels = placeOptions
        .filter(({value}) => placesWithoutChannel.includes(value))
        .map(getChannelLabel);

    const channelOwner = currentNode?.clusterElementType ? 'tool' : 'step';
    const hasRows = rows.length > 0;
    const hasSlackChannel = !!slackChannel;
    const storedExpression = typeof storedValue === 'string' && isExpressionText(storedValue);
    const storedListNamesNobody = storedValue !== undefined && !storedExpression && toEntries(storedValue).length === 0;

    const updateRows = (nextRows: Array<RespondentRowI>) => {
        rowsRef.current = nextRows;

        setRows(nextRows);
    };

    const startSend = (value: unknown): (() => void) => {
        const sentList: SentListI = {savedEntries: getSavedEntries(rowsRef.current), value};

        sentListsRef.current.push(sentList);

        setSaveFailed(false);

        return () => {
            const latest = sentListsRef.current.at(-1) === sentList;

            sentListsRef.current = sentListsRef.current.filter((otherList) => otherList !== sentList);

            if (!latest) {
                return;
            }

            committedEntriesRef.current = toEntries(previousStoredValueRef.current);

            updateRows(restoreRespondentRows(rowsRef.current, storedEntriesRef.current));
            setSaveFailed(true);
        };
    };

    const clearList = () => {
        if (!workflowId || !deleteWorkflowNodeParameterMutation) {
            return;
        }

        deleteProperty(
            workflowId,
            path,
            deleteWorkflowNodeParameterMutation,
            deleteClusterElementParameterMutation,
            startSend(undefined)
        );
    };

    const commitRows = () => {
        commitRowsDebounced.cancel();

        const {currentNode: openNode} = useWorkflowNodeDetailsPanelStore.getState();

        if (!workflowId || openNode?.workflowNodeName !== nodeNameRef.current) {
            return;
        }

        const {entries: nextEntries} = evaluateRespondentRows(rowsRef.current, places);

        updateRows(markRespondentRowsSaved(rowsRef.current, places));

        if (isEqual(nextEntries, committedEntriesRef.current)) {
            if (sentListsRef.current.length === 0) {
                setSaveFailed(false);
            }

            return;
        }

        committedEntriesRef.current = nextEntries;

        if (nextEntries.length === 0) {
            clearList();

            return;
        }

        if (!updateWorkflowNodeParameterMutation) {
            return;
        }

        saveProperty({
            errorCallback: startSend(nextEntries),
            path,
            type: 'ARRAY',
            updateClusterElementParameterMutation,
            updateWorkflowNodeParameterMutation,
            value: nextEntries,
            workflowId,
        });
    };

    const commitRowsDebounced = useDebouncedCallback(commitRows, 600);

    const handleRetry = () => {
        if (storedListNamesNobody && entries.length === 0) {
            clearList();
        } else {
            commitRows();
        }
    };

    const handleRowChange = (key: string, changes: Partial<RespondentRowI>, saveNow?: boolean) => {
        updateRows(rowsRef.current.map((row) => (row.key === key ? {...row, ...changes, changed: true} : row)));

        if (saveNow) {
            commitRows();
        } else {
            commitRowsDebounced();
        }
    };

    const handleRowRemove = (key: string) => {
        updateRows(rowsRef.current.filter((row) => row.key !== key));

        commitRows();
    };

    useEffect(() => {
        onHasItemsChange?.(hasRows);
    }, [hasRows, onHasItemsChange]);

    useEffect(
        () =>
            registerPendingSave(`${path}[]`, {
                cancel: () => commitRowsDebounced.cancel(),
                isPending: () => commitRowsDebounced.isPending(),
            }),
        [commitRowsDebounced, path]
    );

    useEffect(() => {
        const isUnsavedUnconfirmedRow = (row: RespondentRowI) => row.unconfirmed && row.savedEntry === undefined;

        if (hasSlackChannel || !rowsRef.current.some(isUnsavedUnconfirmedRow)) {
            return;
        }

        updateRows(rowsRef.current.map((row) => (isUnsavedUnconfirmedRow(row) ? {...row, unconfirmed: false} : row)));

        commitRowsDebounced();
    }, [commitRowsDebounced, hasSlackChannel]);

    useEffect(() => {
        if (isEqual(storedValue, previousStoredValueRef.current)) {
            return;
        }

        previousStoredValueRef.current = storedValue;

        const answeredIndex = sentListsRef.current.findIndex((sentList) => isEqual(sentList.value, storedValue));

        if (answeredIndex !== -1) {
            storedEntriesRef.current = sentListsRef.current[answeredIndex].savedEntries;
            sentListsRef.current = sentListsRef.current.slice(answeredIndex + 1);

            return;
        }

        const storedEntries = toEntries(storedValue);

        sentListsRef.current = [];
        committedEntriesRef.current = storedEntries;
        rowsRef.current = mergeRespondentRows(rowsRef.current, storedEntries);
        storedEntriesRef.current = getSavedEntries(rowsRef.current);

        setRows(rowsRef.current);
        setSaveFailed(false);
    }, [storedValue]);

    return (
        <div className="space-y-3" onBlur={() => commitRowsDebounced.flush()}>
            {storedValue === undefined && <p className="text-sm text-muted-foreground">{ANYONE_CAN_ANSWER_TEXT}</p>}

            {storedListNamesNobody && (
                <div className="flex items-center justify-between gap-2">
                    <p className="text-sm text-content-destructive-primary">
                        The saved list names nobody, so the step fails.
                    </p>

                    <Button label="Let anyone answer" onClick={clearList} size="sm" type="button" variant="secondary" />
                </div>
            )}

            {hasRows && (
                <ul className="space-y-3">
                    {rows.map((row, index) => (
                        <RespondentRow
                            channelOwner={channelOwner}
                            key={row.key}
                            onChange={(changes, saveNow) => handleRowChange(row.key, changes, saveNow)}
                            onRemove={() => handleRowRemove(row.key)}
                            placeOptions={placeOptions}
                            placesWithoutChannel={placesWithoutChannel}
                            position={index + 1}
                            problem={problems[row.key]}
                            row={row}
                            slackChannel={slackChannel}
                        />
                    ))}
                </ul>
            )}

            {hasRows && missingPlaceLabels.length > 0 && (
                <p className="text-xs text-muted-foreground">
                    {`To add people from ${orListFormat.format(missingPlaceLabels)}, add that channel to the ${channelOwner} first.`}
                </p>
            )}

            {saveFailed && (
                <div className="flex items-center justify-between gap-2" role="alert">
                    <p className="text-sm text-content-destructive-primary">The last change could not be saved.</p>

                    <Button label="Try again" onClick={handleRetry} size="sm" type="button" variant="secondary" />
                </div>
            )}

            <Button
                icon={<PlusIcon />}
                label="Add person"
                onClick={() => updateRows([...rowsRef.current, createRespondentRow()])}
                size="sm"
                type="button"
                variant="secondary"
            />
        </div>
    );
};

export default RespondentsField;

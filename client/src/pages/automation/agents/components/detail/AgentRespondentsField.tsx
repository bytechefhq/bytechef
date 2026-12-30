import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {Label} from '@/components/ui/label';
import getAgentMutationScope from '@/pages/automation/agents/utils/getAgentMutationScope';
import invalidateAgentQueries from '@/pages/automation/agents/utils/invalidateAgentQueries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    RespondentProblemType,
    RespondentRowI,
    createRespondentRow,
    evaluateRespondentRows,
    hasImpossibleSavedId,
    isEmail,
    isExpressionText,
    markRespondentRowsSaved,
    mergeRespondentRows,
    toRespondentRow,
} from '@/pages/platform/workflow-editor/components/properties/respondentRows';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {
    AiAgentRespondent,
    AiAgentRespondentInput,
    AiAgentRespondentPlace,
    AiAgentRespondentsProblem,
    useUpdateAiAgentRespondentsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon, Trash2Icon} from 'lucide-react';
import {FocusEvent, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import isEqual from 'react-fast-compare';

const PLACE_LABELS: Record<AiAgentRespondentPlace, string> = {
    [AiAgentRespondentPlace.Bytechef]: 'ByteChef',
    [AiAgentRespondentPlace.Discord]: 'Discord',
    [AiAgentRespondentPlace.MicrosoftTeamsBot]: 'Microsoft Teams Bot',
    [AiAgentRespondentPlace.Slack]: 'Slack',
    [AiAgentRespondentPlace.Telegram]: 'Telegram',
    [AiAgentRespondentPlace.Whatsapp]: 'WhatsApp',
};

const PLACES: string[] = Object.values(AiAgentRespondentPlace);

const PROBLEM_TEXTS: Record<RespondentProblemType, string> = {
    duplicate: 'Not saved. This person is already in the list.',
    fromAi: 'Not saved yet. Enter an email.',
    malformed: 'Enter an email.',
    missingId: 'Not saved yet. Enter an email.',
    missingPlace: 'Not saved yet. Enter an email.',
    unconfirmed: 'Not saved yet. Enter an email.',
};

const ADD_BUTTON_ID = 'agent-respondent-add';

type SaveNoticeType = 'failed' | 'replaced';

interface AgentRespondentRowI extends RespondentRowI {
    detached?: boolean;
}

interface SentListI {
    baseEntries: unknown[];
    entries: unknown[];
    rows: AgentRespondentRowI[];
    storedEntries?: unknown[];
}

interface AgentRespondentsFieldProps {
    agentId: string;
    respondents: AiAgentRespondent[];
    respondentsProblem?: AiAgentRespondentsProblem | null;
}

const toEntry = ({id, name, place}: AiAgentRespondent): AiAgentRespondentInput => ({
    id,
    ...(name ? {name} : {}),
    place,
});

const isSameEmail = (firstEmail: string, secondEmail: string) =>
    firstEmail.trim().toLowerCase() === secondEmail.trim().toLowerCase();

const getEmailInputId = (key: string) => `agent-respondent-email-${key}`;

const getRemoveButtonId = (key: string) => `agent-respondent-remove-${key}`;

const isUnconfirmedEmail = (email: string) => isExpressionText(email) || !isEmail(email);

const hasUnsavedText = ({changed, id, name, savedEntry}: AgentRespondentRowI) => {
    if (!changed || savedEntry === undefined) {
        return false;
    }

    const savedRow = toRespondentRow(savedEntry);

    return (id.trim() !== '' || name.trim() !== '') && (id !== savedRow.id || name !== savedRow.name);
};

const applySavedRows = (rows: AgentRespondentRowI[], sentRows: AgentRespondentRowI[]): AgentRespondentRowI[] => {
    const savedRows = markRespondentRowsSaved(sentRows, PLACES);

    return rows.map((row) => {
        const rowIndex = sentRows.findIndex((sentRow) => sentRow.key === row.key);

        if (rowIndex === -1) {
            return row;
        }

        const {id, name} = sentRows[rowIndex];
        const savedRow = savedRows[rowIndex];

        return row.id === id && row.name === name ? savedRow : {...row, savedEntry: savedRow.savedEntry};
    });
};

const applyStoredEntries = (rows: AgentRespondentRowI[], storedEntries: unknown[]): AgentRespondentRowI[] => {
    const savedRows = markRespondentRowsSaved(rows, PLACES);

    const isStored = (entry: unknown) => storedEntries.some((storedEntry) => isEqual(storedEntry, entry));

    const adoptedRows = rows.map((row, index) => {
        if (isStored(savedRows[index].savedEntry)) {
            return savedRows[index];
        }

        return hasUnsavedText(row) ? {...row, detached: true, savedEntry: undefined, unconfirmed: true} : row;
    });

    return mergeRespondentRows(adoptedRows, storedEntries);
};

const AgentRespondentsField = ({agentId, respondents, respondentsProblem}: AgentRespondentsFieldProps) => {
    const [initialEntries] = useState<unknown[]>(() => respondents.map(toEntry));
    const [leftRowKeys, setLeftRowKeys] = useState<string[]>([]);
    const [rows, setRows] = useState<AgentRespondentRowI[]>(() => initialEntries.map(toRespondentRow));
    const [saveNotice, setSaveNotice] = useState<SaveNoticeType | undefined>();

    const baseEntriesRef = useRef(initialEntries);
    const focusTargetIdRef = useRef<string | undefined>(undefined);
    const queuedRowsRef = useRef<AgentRespondentRowI[] | undefined>(undefined);
    const rowsRef = useRef(rows);
    const sentListRef = useRef<SentListI | undefined>(undefined);
    const storedEntriesRef = useRef(initialEntries);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canEdit = useHasWorkspaceScope(currentWorkspaceId, 'AGENT_EDIT');

    const queryClient = useQueryClient();

    const {mutate: updateRespondents} = useUpdateAiAgentRespondentsMutation({
        onSettled: (_data, error) => {
            invalidateAgentQueries(queryClient);

            finishSave(!error);
        },
        scope: getAgentMutationScope(agentId),
    });

    const {problems} = useMemo(() => evaluateRespondentRows(rows, PLACES), [rows]);

    const updateRows = useCallback((nextRows: AgentRespondentRowI[]) => {
        rowsRef.current = nextRows;

        setRows(nextRows);
    }, []);

    const takeStoredEntries = useCallback(
        (storedEntries: unknown[]) => {
            const changeIsStored = isEqual(evaluateRespondentRows(rowsRef.current, PLACES).entries, storedEntries);

            baseEntriesRef.current = storedEntries;
            queuedRowsRef.current = queuedRowsRef.current && applyStoredEntries(queuedRowsRef.current, storedEntries);

            updateRows(applyStoredEntries(rowsRef.current, storedEntries));

            const nothingIsLeftToSave = isEqual(evaluateRespondentRows(rowsRef.current, PLACES).entries, storedEntries);

            setSaveNotice((currentNotice) => {
                if (currentNotice !== 'failed' || !nothingIsLeftToSave) {
                    return currentNotice;
                }

                return changeIsStored ? undefined : 'replaced';
            });
        },
        [updateRows]
    );

    const saveRows = (rowsToSave: AgentRespondentRowI[], force?: boolean) => {
        if (sentListRef.current) {
            queuedRowsRef.current = rowsToSave;

            return;
        }

        const {entries} = evaluateRespondentRows(rowsToSave, PLACES);

        setSaveNotice((currentNotice) => (currentNotice === 'failed' ? undefined : currentNotice));

        if (!force && isEqual(entries, baseEntriesRef.current)) {
            return;
        }

        sentListRef.current = {baseEntries: baseEntriesRef.current, entries, rows: rowsToSave};

        updateRespondents({
            baseRespondents: baseEntriesRef.current as AiAgentRespondentInput[],
            id: agentId,
            respondents: entries as AiAgentRespondentInput[],
        });
    };

    const finishSave = (saved: boolean) => {
        const sentList = sentListRef.current;

        if (!sentList) {
            return;
        }

        sentListRef.current = undefined;

        if (saved) {
            baseEntriesRef.current = sentList.entries;
            queuedRowsRef.current = queuedRowsRef.current && applySavedRows(queuedRowsRef.current, sentList.rows);

            updateRows(applySavedRows(rowsRef.current, sentList.rows));
        } else {
            setSaveNotice('failed');
        }

        const storedEntries = saved ? sentList.storedEntries : storedEntriesRef.current;

        const storedEntriesAreOld = saved && isEqual(storedEntries, sentList.baseEntries);

        if (storedEntries && !storedEntriesAreOld && !isEqual(storedEntries, baseEntriesRef.current)) {
            takeStoredEntries(storedEntries);
        }

        const queuedRows = queuedRowsRef.current;

        queuedRowsRef.current = undefined;

        if (queuedRows) {
            saveRows(queuedRows);
        }
    };

    const changeRows = (nextRows: AgentRespondentRowI[]) => {
        setSaveNotice((currentNotice) => (currentNotice === 'replaced' ? undefined : currentNotice));

        updateRows(nextRows);
    };

    const handleAddClick = () => {
        const newRow = {...createRespondentRow(), place: AiAgentRespondentPlace.Bytechef};

        focusTargetIdRef.current = getEmailInputId(newRow.key);

        changeRows([...rowsRef.current, newRow]);
    };

    const handleAddAgainClick = (key: string) => {
        focusTargetIdRef.current = getEmailInputId(key);

        setLeftRowKeys((currentKeys) => (currentKeys.includes(key) ? currentKeys : [...currentKeys, key]));

        changeRows(
            rowsRef.current.map((row) =>
                row.key === key ? {...row, detached: false, unconfirmed: isUnconfirmedEmail(row.id)} : row
            )
        );

        saveRows(rowsRef.current);
    };

    const handleRowChange = (key: string, changes: Partial<Pick<RespondentRowI, 'id' | 'name'>>) =>
        changeRows(
            rowsRef.current.map((row) => {
                if (row.key !== key) {
                    return row;
                }

                const nextRow = {...row, ...changes, changed: true};

                return {...nextRow, unconfirmed: !!nextRow.detached || isUnconfirmedEmail(nextRow.id)};
            })
        );

    const handleRowBlur = (key: string, event: FocusEvent<HTMLElement>) => {
        if (event.currentTarget.contains(event.relatedTarget)) {
            return;
        }

        setLeftRowKeys((currentKeys) => (currentKeys.includes(key) ? currentKeys : [...currentKeys, key]));

        saveRows(rowsRef.current);
    };

    const handleRemoveClick = (key: string) => {
        const removedIndex = rowsRef.current.findIndex((row) => row.key === key);
        const remainingRows = rowsRef.current.filter((row) => row.key !== key);

        const neighbour = remainingRows[Math.min(removedIndex, remainingRows.length - 1)];

        focusTargetIdRef.current = neighbour ? getRemoveButtonId(neighbour.key) : ADD_BUTTON_ID;

        changeRows(remainingRows);

        saveRows(rowsRef.current);
    };

    const getProblemText = (row: AgentRespondentRowI) => {
        if (hasImpossibleSavedId(row)) {
            return PROBLEM_TEXTS.malformed;
        }

        const problem = problems[row.key];

        if (row.detached) {
            return 'Not saved. This person was changed or removed in the meantime.';
        }

        if (!problem || (row.changed && !leftRowKeys.includes(row.key))) {
            return undefined;
        }

        return row.changed && row.savedEntry !== undefined
            ? `${PROBLEM_TEXTS[problem]} The previous entry stays in use.`
            : PROBLEM_TEXTS[problem];
    };

    useEffect(() => {
        const storedEntries = respondents.map(toEntry);

        if (isEqual(storedEntries, storedEntriesRef.current)) {
            return;
        }

        storedEntriesRef.current = storedEntries;

        if (sentListRef.current) {
            sentListRef.current.storedEntries = storedEntries;
        } else if (!isEqual(storedEntries, baseEntriesRef.current)) {
            takeStoredEntries(storedEntries);
        }
    }, [respondents, takeStoredEntries]);

    useEffect(() => {
        const focusTargetId = focusTargetIdRef.current;

        if (!focusTargetId) {
            return;
        }

        focusTargetIdRef.current = undefined;

        document.getElementById(focusTargetId)?.focus();
    }, [rows]);

    return (
        <fieldset
            aria-describedby="agent-respondents-description"
            className="ml-1 space-y-3 border-0 border-l border-stroke-neutral-secondary p-0 pl-4"
        >
            <legend className="float-left w-full text-sm leading-5 font-medium text-content-neutral-primary">
                Who can answer approvals
            </legend>

            <p className="clear-both text-sm text-content-neutral-secondary" id="agent-respondents-description">
                Only these people can approve or discard. Leave empty to let anyone who gets the request answer.
            </p>

            {rows.map((row, index) => {
                const rowNumber = index + 1;
                const problemText = getProblemText(row);

                const hasNoActiveAccount = respondents.some(
                    (respondent) =>
                        respondent.place === AiAgentRespondentPlace.Bytechef &&
                        respondent.activeAccount === false &&
                        isSameEmail(respondent.id, row.id)
                );

                const removeButton = canEdit && (
                    <Button
                        aria-label={`Remove person ${rowNumber}`}
                        icon={<Trash2Icon />}
                        id={getRemoveButtonId(row.key)}
                        onClick={() => handleRemoveClick(row.key)}
                        size="icon"
                        type="button"
                        variant="ghost"
                    />
                );

                if (row.place !== AiAgentRespondentPlace.Bytechef) {
                    return (
                        <div className="flex items-center justify-between gap-2" key={row.key}>
                            <div className="text-sm">
                                <p>{`${PLACE_LABELS[row.place as AiAgentRespondentPlace]}: ${row.name ? `${row.name} (${row.id})` : row.id}`}</p>

                                <p className="text-content-neutral-secondary">
                                    Can answer only in the conversation that started the run.
                                </p>
                            </div>

                            {removeButton}
                        </div>
                    );
                }

                return (
                    <div className="space-y-1" key={row.key}>
                        <div
                            className="flex items-end gap-2"
                            onBlur={canEdit ? (event) => handleRowBlur(row.key, event) : undefined}
                        >
                            <div className="flex-1 space-y-1">
                                <Label htmlFor={getEmailInputId(row.key)}>Email</Label>

                                <Input
                                    aria-label={`Email of person ${rowNumber}`}
                                    id={getEmailInputId(row.key)}
                                    onChange={(event) => handleRowChange(row.key, {id: event.target.value})}
                                    readOnly={!canEdit}
                                    type="email"
                                    value={row.id}
                                />
                            </div>

                            <div className="flex-1 space-y-1">
                                <Label htmlFor={`agent-respondent-name-${row.key}`}>Name</Label>

                                <Input
                                    aria-label={`Name of person ${rowNumber}`}
                                    id={`agent-respondent-name-${row.key}`}
                                    onChange={(event) => handleRowChange(row.key, {name: event.target.value})}
                                    readOnly={!canEdit}
                                    value={row.name}
                                />
                            </div>

                            {removeButton}
                        </div>

                        {problemText && (
                            <div className="flex items-center justify-between gap-2">
                                <p className="text-sm text-content-destructive-primary">{problemText}</p>

                                {row.detached && canEdit && (
                                    <Button
                                        aria-label={`Add person ${rowNumber} again`}
                                        label="Add again"
                                        onClick={() => handleAddAgainClick(row.key)}
                                        size="sm"
                                        type="button"
                                        variant="secondary"
                                    />
                                )}
                            </div>
                        )}

                        {!problemText && hasNoActiveAccount && (
                            <p className="text-sm text-content-destructive-primary">
                                No active account uses this email.
                            </p>
                        )}
                    </div>
                );
            })}

            {respondentsProblem === AiAgentRespondentsProblem.Unreadable && (
                <div className="flex items-center justify-between gap-2">
                    <div className="space-y-1 text-sm text-content-destructive-primary">
                        <p>
                            The saved list can&apos;t be used, so nobody can answer and the project can&apos;t be
                            published.
                        </p>

                        {canEdit && (
                            <p>
                                Entries that can&apos;t be read are not shown. Your next change here, or saving the
                                list, removes them.
                            </p>
                        )}
                    </div>

                    {canEdit && (
                        <Button
                            label={rows.length > 0 ? 'Save this list' : 'Let anyone answer'}
                            onClick={() => saveRows(rowsRef.current, true)}
                            size="sm"
                            type="button"
                            variant="secondary"
                        />
                    )}
                </div>
            )}

            {saveNotice === 'failed' && (
                <div className="flex items-center justify-between gap-2" role="alert">
                    <p className="text-sm text-content-destructive-primary">The last change could not be saved.</p>

                    <Button
                        label="Try again"
                        onClick={() => saveRows(rowsRef.current, true)}
                        size="sm"
                        type="button"
                        variant="secondary"
                    />
                </div>
            )}

            {saveNotice === 'replaced' && (
                <p className="text-sm text-content-destructive-primary" role="alert">
                    Your last change was not saved. The list shows what is saved now.
                </p>
            )}

            {canEdit && (
                <Button
                    icon={<PlusIcon />}
                    id={ADD_BUTTON_ID}
                    label="Add person"
                    onClick={handleAddClick}
                    size="sm"
                    type="button"
                    variant="outline"
                />
            )}

            {respondentsProblem === AiAgentRespondentsProblem.NobodyCanAnswer && (
                <p className="text-sm text-content-destructive-primary">
                    The project can&apos;t be published until someone on this list can answer.
                </p>
            )}

            <p className="text-sm text-muted-foreground">
                They answer signed in to ByteChef: in an AI Hub chat, on the approval page or under Approval Tasks.
                People who sign in only through SAML can&apos;t. A sub-agent uses its own list. When you test the agent,
                you answer its approvals yourself and this list is not used. Exported files and shared project templates
                contain these emails.
            </p>
        </fieldset>
    );
};

export default AgentRespondentsField;

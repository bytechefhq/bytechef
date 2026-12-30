import {isPlainObject} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import {isEmptyExpressionValue} from '@/pages/platform/workflow-editor/components/properties/respondentsProperty';
import {getRandomId} from '@/shared/util/random-utils';
import isEqual from 'react-fast-compare';

export type RespondentProblemType = 'duplicate' | 'fromAi' | 'malformed' | 'missingId' | 'missingPlace' | 'unconfirmed';

export interface RespondentRowI {
    changed: boolean;
    editable: boolean;
    id: string;
    key: string;
    name: string;
    place: string;
    savedEntry?: unknown;
    unconfirmed: boolean;
}

interface EvaluatedRowsI {
    entries: Array<unknown>;
    problems: Record<string, RespondentProblemType | undefined>;
}

const FROM_AI_CALL = 'fromAi(';
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+$/;
const GUID_REGEX = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
const NUMBER_REGEX = /^\d+$/;
const PHONE_NUMBER_DIGITS_REGEX = /^[1-9]\d{6,14}$/;
const SLACK_USER_ID_REGEX = /^[UW](?=[A-Z]*\d)[A-Z0-9]{8,}$/;

const isOptionalText = (value: unknown) => value === undefined || value === null || typeof value === 'string';

const toText = (value: unknown) => (value === undefined || value === null ? '' : String(value));

export function isExpressionText(value: string): boolean {
    return value.startsWith('=') || value.includes('${') || value.includes('#{');
}

export function isSlackUserId(value: string): boolean {
    return SLACK_USER_ID_REGEX.test(value.trim());
}

export function isEmail(value: string): boolean {
    return EMAIL_REGEX.test(value.trim());
}

function isPossibleId(place: string, id: string): boolean {
    switch (place) {
        case 'BYTECHEF':
            return isEmail(id);
        case 'DISCORD':
        case 'TELEGRAM':
            return NUMBER_REGEX.test(id);
        case 'MICROSOFT_TEAMS_BOT':
            return GUID_REGEX.test(id);
        case 'WHATSAPP':
            return PHONE_NUMBER_DIGITS_REGEX.test(id.replace(/[^0-9]/g, ''));
        default:
            return true;
    }
}

export function createRespondentRow(): RespondentRowI {
    return {changed: true, editable: true, id: '', key: getRandomId(), name: '', place: '', unconfirmed: false};
}

export function toRespondentRow(savedEntry: unknown): RespondentRowI {
    const row = {...createRespondentRow(), changed: false, savedEntry};

    if (!isPlainObject(savedEntry)) {
        return {...row, editable: false};
    }

    const {id, name, place} = savedEntry as Record<string, unknown>;

    if (!isOptionalText(place) || !isOptionalText(name) || !(isOptionalText(id) || typeof id === 'number')) {
        return {...row, editable: false};
    }

    return {...row, id: toText(id), name: toText(name), place: toText(place)};
}

export function getSavedPlace({savedEntry}: RespondentRowI): string {
    return isPlainObject(savedEntry) ? toText((savedEntry as Record<string, unknown>).place) : '';
}

export function hasImpossibleSavedId({editable, id, place, savedEntry}: RespondentRowI): boolean {
    if (!editable || !isPlainObject(savedEntry)) {
        return false;
    }

    const savedRow = savedEntry as Record<string, unknown>;

    const idText = id.trim();

    if (!idText || isExpressionText(idText) || savedRow.place !== place || toText(savedRow.id).trim() !== idText) {
        return false;
    }

    return !isPossibleId(place, idText);
}

function getRowEntry({id, name, place, savedEntry}: RespondentRowI): Record<string, unknown> {
    const entry: Record<string, unknown> = isPlainObject(savedEntry)
        ? {...(savedEntry as Record<string, unknown>)}
        : {};

    if (toText(entry.id) !== id.trim()) {
        entry.id = id.trim();
    }

    entry.place = place;

    if (name.trim()) {
        entry.name = name.trim();
    } else {
        delete entry.name;
    }

    return entry;
}

function getIdentity(entry: unknown): string {
    if (!isPlainObject(entry)) {
        return JSON.stringify(entry) ?? '';
    }

    const {id, place} = entry as Record<string, unknown>;

    const idText = toText(id).trim();

    if (place === 'BYTECHEF' || place === 'MICROSOFT_TEAMS_BOT') {
        return `${place}:${idText.toLowerCase()}`;
    }

    if (place === 'WHATSAPP' && !isExpressionText(idText)) {
        return `${place}:${idText.replace(/[^0-9]/g, '') || idText}`;
    }

    return `${toText(place)}:${idText}`;
}

function getRowProblem(row: RespondentRowI, places: Array<string>): RespondentProblemType | undefined {
    const {changed, editable, id, place, savedEntry, unconfirmed} = row;

    if (!editable) {
        return isExpressionText(typeof savedEntry === 'string' ? savedEntry : (JSON.stringify(savedEntry) ?? ''))
            ? undefined
            : 'malformed';
    }

    const placeKnown = places.includes(place) || isExpressionText(place);

    if (!changed) {
        return placeKnown && !isEmptyExpressionValue(id) && !id.includes(FROM_AI_CALL) ? undefined : 'malformed';
    }

    if (!placeKnown) {
        return 'missingPlace';
    }

    if (isEmptyExpressionValue(id.trim())) {
        return 'missingId';
    }

    if (id.includes(FROM_AI_CALL)) {
        return 'fromAi';
    }

    return unconfirmed ? 'unconfirmed' : undefined;
}

export function evaluateRespondentRows(rows: Array<RespondentRowI>, places: Array<string>): EvaluatedRowsI {
    const problems: EvaluatedRowsI['problems'] = {};
    const identities = new Set<string>();

    rows.forEach((row) => {
        problems[row.key] = getRowProblem(row, places);

        if (row.savedEntry !== undefined && (!row.changed || problems[row.key])) {
            identities.add(getIdentity(row.savedEntry));
        }
    });

    const entries: Array<unknown> = [];

    rows.forEach((row) => {
        if (row.changed && !problems[row.key]) {
            const entry = getRowEntry(row);
            const identity = getIdentity(entry);

            if (!identities.has(identity)) {
                identities.add(identity);

                entries.push(entry);

                return;
            }

            problems[row.key] = 'duplicate';
        }

        if (row.savedEntry !== undefined) {
            entries.push(row.savedEntry);
        }
    });

    return {entries, problems};
}

export function markRespondentRowsSaved(rows: Array<RespondentRowI>, places: Array<string>): Array<RespondentRowI> {
    const {problems} = evaluateRespondentRows(rows, places);

    return rows.map((row) =>
        row.changed && !problems[row.key] ? {...row, changed: false, savedEntry: getRowEntry(row)} : row
    );
}

export function restoreRespondentRows(
    rows: Array<RespondentRowI>,
    storedEntries: ReadonlyMap<string, unknown>
): Array<RespondentRowI> {
    return rows.map((row) => {
        const storedEntry = storedEntries.get(row.key);

        return isEqual(row.savedEntry, storedEntry) ? row : {...row, changed: true, savedEntry: storedEntry};
    });
}

export function mergeRespondentRows(rows: Array<RespondentRowI>, savedEntries: Array<unknown>): Array<RespondentRowI> {
    const remainingRows = [...rows];

    const savedRows = savedEntries.map((savedEntry) => {
        const rowIndex = remainingRows.findIndex(
            (row) => row.savedEntry !== undefined && isEqual(row.savedEntry, savedEntry)
        );

        return rowIndex === -1 ? toRespondentRow(savedEntry) : remainingRows.splice(rowIndex, 1)[0];
    });

    return [...savedRows, ...remainingRows.filter((row) => row.savedEntry === undefined)];
}

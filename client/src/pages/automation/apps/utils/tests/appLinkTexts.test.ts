import {AppDataTableOperation, ColumnType} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {
    describeConfirmAgain,
    describeLink,
    describeLinkTexts,
    describeMovedLinks,
    getTableLinkTexts,
    isColumnWritable,
} from '../appLinkTexts';

const READ_SENTENCE =
    "With each row, the app also shows name and city of its entry in 'customers' (column 'customer').";

const WRITE_SENTENCE =
    "Everyone who can use the app can search and see every entry in 'customers' (name, city), to choose one.";

const DELETE_SENTENCE =
    "An entry in 'customers' that is in use can then no longer be deleted: not in this app, in other apps, in workflows or on the data table page.";

const link = {
    blocksDeletes: false,
    column: 'customer',
    columns: ['name', 'city'],
    labelColumn: 'name',
    readable: true,
    tableName: 'customers',
    writable: false,
};

const linkNeed = {
    column: 'customer',
    columns: [
        {name: 'name', type: ColumnType.String},
        {name: 'city', type: ColumnType.String},
    ],
    labelColumn: 'name',
    tableName: 'customers',
};

describe('describeLink', () => {
    it.each([
        [true, false, [READ_SENTENCE]],
        [true, true, [READ_SENTENCE, WRITE_SENTENCE]],
        [false, true, [WRITE_SENTENCE]],
        [false, false, []],
    ])('says only what a link really opens (readable: %s, writable: %s)', (readable, writable, sentences) => {
        expect(describeLink({...link, readable, writable})).toEqual(sentences);
    });

    it.each([true, false])(
        'says that a link blocks deletes, whether the app reads the table (%s) or not',
        (readable) => {
            expect(describeLink({...link, blocksDeletes: true, readable})).toContain(DELETE_SENTENCE);
        }
    );

    it('marks the sentences about every entry and about deleting as warnings', () => {
        expect(describeLinkTexts({...link, blocksDeletes: true, writable: true})).toEqual([
            {text: READ_SENTENCE, warning: false},
            {text: WRITE_SENTENCE, warning: true},
            {text: DELETE_SENTENCE, warning: true},
        ]);
    });

    it('joins one, two and three columns and never leaves out the label', () => {
        expect(describeLink({...link, columns: ['name']})[0]).toContain('also shows name of its entry');
        expect(describeLink({...link, columns: ['name', 'city', 'street']})[0]).toContain(
            'also shows name, city and street of its entry'
        );
        expect(describeLink({...link, columns: ['city']})[0]).toContain('also shows name and city of its entry');
    });

    it('names the column when the table is not known, and still says what is opened', () => {
        const unknownLink = {...link, blocksDeletes: true, tableName: undefined, writable: true};

        expect(describeLink(unknownLink)).toEqual([
            "With each row, the app also shows name and city of its entry in the table that the column 'customer' links to.",
            "Everyone who can use the app can search and see every entry in the table that the column 'customer' links to (name, city), to choose one.",
            "An entry in the table that the column 'customer' links to that is in use can then no longer be deleted: not in this app, in other apps, in workflows or on the data table page.",
        ]);
        expect(describeLink({...unknownLink, columns: [], labelColumn: undefined})).toEqual([
            "With each row, the app also shows columns of its entry in the table that the column 'customer' links to.",
            "Everyone who can use the app can search and see every entry in the table that the column 'customer' links to, to choose one.",
            expect.stringContaining('can then no longer be deleted'),
        ]);
    });

    it('makes hidden characters of every name visible and shortens no name', () => {
        const longName = 'a'.repeat(300);

        const text = describeLink({
            ...link,
            column: 'cust\u202Eomer',
            columns: ['na\u200Bme', longName],
            labelColumn: 'na\u200Bme',
            tableName: 'pay\u202Eroll',
        })[0];

        expect(text).toContain("'pay<U+202E>roll' (column 'cust<U+202E>omer')");
        expect(text).toContain(`na<U+200B>me and ${longName} of`);
    });
});

describe('the links of a standalone app', () => {
    const openNeed = {
        links: [linkNeed],
        operations: [AppDataTableOperation.Read, AppDataTableOperation.Create],
        ownerColumn: null,
        writableColumns: ['customer'],
    };

    const VISITOR_WRITE_SENTENCE =
        "Whoever the app lets in can search and see every entry in 'customers' (name, city), to choose one.";

    it.each([
        [true, null, [READ_SENTENCE, VISITOR_WRITE_SENTENCE]],
        [true, 'owner_id', [READ_SENTENCE, WRITE_SENTENCE]],
        [false, null, [READ_SENTENCE, WRITE_SENTENCE]],
    ])(
        'changes only the beginning of the sentence about every entry (standalone: %s, owner column: %s)',
        (isStandalone, ownerColumn, sentences) => {
            expect(getTableLinkTexts({...openNeed, ownerColumn}, [], isStandalone).map(({text}) => text)).toEqual(
                sentences
            );
        }
    );

    it('keeps the conditions of both sentences', () => {
        const toTexts = (overrides: Partial<typeof openNeed>) =>
            getTableLinkTexts({...openNeed, ...overrides}, [], true).map(({text}) => text);

        expect(toTexts({writableColumns: []})).toEqual([READ_SENTENCE]);
        expect(toTexts({operations: [AppDataTableOperation.Update]})).toEqual([VISITOR_WRITE_SENTENCE]);
        expect(toTexts({operations: [AppDataTableOperation.Delete]})).toEqual([]);
    });
});

describe('describeMovedLinks', () => {
    it('names each column whose link moved', () => {
        expect(describeMovedLinks(['customer', 'ow\u202Ener'])).toEqual([
            {
                text: "The column 'customer' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.",
                warning: true,
            },
            {
                text: "The column 'ow<U+202E>ner' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.",
                warning: true,
            },
        ]);
    });

    it('says nothing without a moved link', () => {
        expect(describeMovedLinks([])).toEqual([]);
    });
});

describe('describeConfirmAgain', () => {
    it('says who can confirm the table again', () => {
        expect(describeConfirmAgain('2', true)).toBe('The app cannot use the table until you confirm it again.');
        expect(describeConfirmAgain('2', false)).toBe(
            'The app cannot use the table until someone who may manage apps in Production confirms it again: a workspace admin there, or a member whose role includes APP_MANAGE there.'
        );
    });
});

describe('getTableLinkTexts', () => {
    it('leaves out a link that moved', () => {
        const need = {
            links: [linkNeed, {...linkNeed, column: 'supplier', tableName: 'suppliers'}],
            operations: [AppDataTableOperation.Read],
            ownerColumn: null,
            writableColumns: [],
        };

        const texts = getTableLinkTexts(need, [linkNeed.column.toUpperCase()]).map(({text}) => text);

        expect(texts).toHaveLength(1);
        expect(texts[0]).toContain("'suppliers'");
    });

    const toTexts = (operations: AppDataTableOperation[], writableColumns: string[]) =>
        getTableLinkTexts({links: [linkNeed], operations, ownerColumn: null, writableColumns}).map(({text}) => text);

    it('takes what the app reads and writes from the need', () => {
        const {Create, Delete, Read, Update} = AppDataTableOperation;

        expect(toTexts([Read], [])).toEqual([READ_SENTENCE]);
        expect(toTexts([Read, Create], ['customer'])).toEqual([READ_SENTENCE, WRITE_SENTENCE]);
        expect(toTexts([Update], ['Customer'])).toEqual([WRITE_SENTENCE]);
        expect(toTexts([Create], ['title'])).toEqual([]);
        expect(toTexts([Read, Delete], ['customer'])).toEqual([READ_SENTENCE]);
    });
});

describe('isColumnWritable', () => {
    it('needs an operation that writes and the column among the writable ones', () => {
        expect(isColumnWritable({operations: ['CREATE'], writableColumns: ['CUSTOMER']}, 'customer')).toBe(true);
        expect(isColumnWritable({operations: ['READ', 'DELETE'], writableColumns: ['customer']}, 'customer')).toBe(
            false
        );
        expect(isColumnWritable({operations: ['UPDATE'], writableColumns: []}, 'customer')).toBe(false);
    });
});

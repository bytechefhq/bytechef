import {
    AppDataTableOperation,
    AppHostingTarget,
    AppServerSetValueType,
    AppUserAuthMode,
} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {describeMissingTableRight, describeTableVisitors, toTableVisitorContext} from '../appTableVisitorTexts';

const {Create, Delete, Read, Update} = AppDataTableOperation;

const SIGN_IN_SENTENCE = 'This table needs sign-in, which is switched off for this app.';

const tableNeed = {operations: [Read], ownerColumn: null, serverSetValues: []};

const callerIdNeed = {
    ...tableNeed,
    serverSetValues: [{column: 'created_by', type: AppServerSetValueType.CallerId, value: null}],
};

const standalone = {isSignInOff: false, isStandalone: true};

describe('describeTableVisitors', () => {
    it.each([
        [[Read], 'Whoever the app lets in can see these rows.'],
        [[Update], 'Whoever the app lets in can change these rows.'],
        [[Delete], 'Whoever the app lets in can delete these rows.'],
        [[Create], 'Whoever the app lets in can add rows to this table.'],
        [[Delete, Update], 'Whoever the app lets in can change and delete these rows.'],
        [[Read, Update, Delete], 'Whoever the app lets in can see, change and delete these rows.'],
        [[Delete, Update, Create, Read], 'Whoever the app lets in can see, add, change and delete these rows.'],
    ])('names what the operations %s allow', (operations, sentence) => {
        expect(describeTableVisitors({...standalone, tableNeed: {...tableNeed, operations}})).toEqual([sentence]);
    });

    it('says nothing without an operation', () => {
        expect(describeTableVisitors({...standalone, tableNeed: {...tableNeed, operations: []}})).toEqual([]);
    });

    it.each([
        ['on', false, []],
        ['off', true, [SIGN_IN_SENTENCE]],
        ['not known', undefined, []],
    ])('says of a table with an owner column only that it needs sign-in (%s)', (_label, isSignInOff, sentences) => {
        expect(
            describeTableVisitors({
                isSignInOff,
                isStandalone: true,
                tableNeed: {...tableNeed, operations: [Read, Delete], ownerColumn: 'owner_id'},
            })
        ).toEqual(sentences);
    });

    it.each([
        ['on', false, ['Whoever the app lets in can see these rows.']],
        ['off', true, ['Whoever the app lets in can see these rows.', SIGN_IN_SENTENCE]],
        ['not known', undefined, ['Whoever the app lets in can see these rows.']],
    ])('says both of a table that stores who calls (sign-in %s)', (_label, isSignInOff, sentences) => {
        expect(describeTableVisitors({isSignInOff, isStandalone: true, tableNeed: callerIdNeed})).toEqual(sentences);
    });

    it('asks for no sign-in for another value the server sets', () => {
        expect(
            describeTableVisitors({
                isSignInOff: true,
                isStandalone: true,
                tableNeed: {
                    ...tableNeed,
                    serverSetValues: [{column: 'created_at', type: AppServerSetValueType.Now, value: null}],
                },
            })
        ).toEqual(['Whoever the app lets in can see these rows.']);
    });

    it('says nothing for an app ByteChef runs', () => {
        expect(describeTableVisitors({isSignInOff: true, isStandalone: false, tableNeed: callerIdNeed})).toEqual([]);
        expect(
            describeTableVisitors({
                isSignInOff: true,
                isStandalone: false,
                tableNeed: {...tableNeed, ownerColumn: 'owner_id'},
            })
        ).toEqual([]);
    });
});

describe('toTableVisitorContext', () => {
    it.each([
        [AppHostingTarget.Bytechef, AppUserAuthMode.None, {isSignInOff: true, isStandalone: false}],
        [AppHostingTarget.SelfHosted, AppUserAuthMode.Optional, {isSignInOff: false, isStandalone: true}],
        [AppHostingTarget.Vercel, AppUserAuthMode.Required, {isSignInOff: false, isStandalone: true}],
        [AppHostingTarget.Vercel, AppUserAuthMode.None, {isSignInOff: true, isStandalone: true}],
    ])('reads the hosting target %s and the sign-in %s', (hostingTarget, userAuthMode, context) => {
        expect(toTableVisitorContext({hostingTarget, userAuthMode})).toEqual(context);
    });
});

describe('describeMissingTableRight', () => {
    const SEE_SENTENCE = 'You need the right to see data tables in Production to connect one to this app.';

    const EDIT_SENTENCE =
        'The app writes to this table, so you need the right to edit data tables in Production to connect it.';

    it.each([
        [false, false, [Read], SEE_SENTENCE],
        [false, false, [Delete], SEE_SENTENCE],
        [true, false, [Read], undefined],
        [true, false, [Create], EDIT_SENTENCE],
        [true, false, [Read, Update], EDIT_SENTENCE],
        [true, false, [Delete], EDIT_SENTENCE],
        [true, true, [Read, Delete], undefined],
    ])('names the missing right (see: %s, edit: %s, %s)', (canView, canEdit, operations, sentence) => {
        expect(describeMissingTableRight({canEdit, canView, environmentName: 'Production', operations})).toBe(sentence);
    });
});

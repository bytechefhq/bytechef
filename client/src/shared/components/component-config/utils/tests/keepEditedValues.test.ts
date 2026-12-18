import {describe, expect, it} from 'vitest';

import keepEditedValues from '../keepEditedValues';

describe('keepEditedValues', () => {
    it('takes the new defaults of untouched values and keeps the edited ones', () => {
        expect(
            keepEditedValues({
                currentValues: {channel: '#sales', text: '', unit: 'C'},
                nextDefaults: {channel: "=fromAi('channel')", text: "=fromAi('text')", unit: 'F'},
                previousDefaults: {unit: 'C'},
            })
        ).toEqual({channel: '#sales', text: "=fromAi('text')", unit: 'F'});
    });

    it('keeps a default the user cleared empty', () => {
        expect(
            keepEditedValues({currentValues: {unit: ''}, nextDefaults: {unit: 'C'}, previousDefaults: {unit: 'C'}})
        ).toEqual({unit: ''});
    });

    it('looks inside nested objects', () => {
        expect(
            keepEditedValues({
                currentValues: {message: {body: undefined, subject: 'Hello'}},
                nextDefaults: {message: {body: "=fromAi('body')", subject: "=fromAi('subject')"}},
                previousDefaults: {},
            })
        ).toEqual({message: {body: "=fromAi('body')", subject: 'Hello'}});
    });
});

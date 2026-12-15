import {describe, expect, it} from 'vitest';

import fillEmptyToolInputs from '../fillEmptyToolInputs';

describe('fillEmptyToolInputs', () => {
    it('fills only the inputs that have no value', () => {
        expect(
            fillEmptyToolInputs(
                {channel: '#general', text: null, thread: ''},
                {channel: "=fromAi('channel')", text: "=fromAi('text')", thread: "=fromAi('thread')"}
            )
        ).toEqual({channel: '#general', text: "=fromAi('text')", thread: "=fromAi('thread')"});
    });

    it('expands the paths of nested inputs', () => {
        expect(fillEmptyToolInputs({}, {'message.body': "=fromAi('message_body')"})).toEqual({
            message: {body: "=fromAi('message_body')"},
        });
    });

    it('fills the empty inputs of a partly filled object', () => {
        expect(
            fillEmptyToolInputs(
                {message: {body: null, subject: 'Hello'}},
                {'message.body': "=fromAi('message_body')", 'message.subject': "=fromAi('message_subject')"}
            )
        ).toEqual({message: {body: "=fromAi('message_body')", subject: 'Hello'}});
    });

    it('keeps the parameters when nothing is seeded', () => {
        expect(fillEmptyToolInputs({amount: null})).toEqual({amount: null});
    });
});

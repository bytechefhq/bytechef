import {describe, expect, it} from 'vitest';

import {chooseOption, createEmptyAnswers, hasAnswer, typeOther} from '../chat/questionAnswers';

import type {ChatQuestionI} from '../chat/chatTypes';

const OPTIONS = ['A', 'B', 'C'].map((label) => ({description: null, label}));

const ONE: ChatQuestionI = {header: null, multiple: false, options: OPTIONS, text: 'Which one?'};
const MANY: ChatQuestionI = {...ONE, multiple: true};

describe('questionAnswers', () => {
    it('starts with an empty answer for each question', () => {
        expect(createEmptyAnswers([ONE, MANY])).toEqual([{optionIndexes: []}, {optionIndexes: []}]);
        expect(hasAnswer(createEmptyAnswers([ONE, MANY]))).toBe(false);
    });

    it('takes one choice or the other text for a question with one answer', () => {
        expect(chooseOption(ONE, {optionIndexes: [0], other: 'D'}, 2)).toEqual({optionIndexes: [2]});
        expect(typeOther(ONE, {optionIndexes: [2]}, 'D')).toEqual({optionIndexes: [], other: 'D'});
        expect(typeOther(ONE, {optionIndexes: [2]}, '')).toEqual({optionIndexes: [2], other: ''});
    });

    it('adds and removes choices of a question with more answers', () => {
        expect(chooseOption(MANY, {optionIndexes: [2], other: 'D'}, 0)).toEqual({optionIndexes: [0, 2], other: 'D'});
        expect(chooseOption(MANY, {optionIndexes: [0, 2]}, 0)).toEqual({optionIndexes: [2]});
        expect(typeOther(MANY, {optionIndexes: [2]}, 'D')).toEqual({optionIndexes: [2], other: 'D'});
    });

    it('does not count blank text as an answer', () => {
        expect(hasAnswer([{optionIndexes: [], other: '  '}])).toBe(false);
        expect(hasAnswer([{optionIndexes: []}, {optionIndexes: [], other: 'D'}])).toBe(true);
        expect(hasAnswer([{optionIndexes: [0]}])).toBe(true);
    });
});

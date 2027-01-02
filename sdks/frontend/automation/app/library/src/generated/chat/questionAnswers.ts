import type {ChatQuestionAnswerI, ChatQuestionI} from './chatTypes';

export const MAX_OTHER_LENGTH = 4000;

export function createEmptyAnswers(questions: ChatQuestionI[]): ChatQuestionAnswerI[] {
    return questions.map(() => ({optionIndexes: []}));
}

export function chooseOption({multiple}: ChatQuestionI, answer: ChatQuestionAnswerI, index: number) {
    const {optionIndexes} = answer;

    if (!multiple) {
        return {optionIndexes: [index]};
    }

    return {
        ...answer,
        optionIndexes: optionIndexes.includes(index)
            ? optionIndexes.filter((optionIndex) => optionIndex !== index)
            : [...optionIndexes, index].sort((firstIndex, secondIndex) => firstIndex - secondIndex),
    };
}

export function typeOther({multiple}: ChatQuestionI, {optionIndexes}: ChatQuestionAnswerI, other: string) {
    return {optionIndexes: multiple || other === '' ? optionIndexes : [], other};
}

export function hasAnswer(answers: ChatQuestionAnswerI[]) {
    return answers.some(({optionIndexes, other = ''}) => optionIndexes.length > 0 || other.trim() !== '');
}

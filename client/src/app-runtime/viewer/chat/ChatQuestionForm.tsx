import {type FormEvent, useId, useState} from 'react';

import {
    MAX_OTHER_LENGTH,
    chooseOption,
    createEmptyAnswers,
    hasAnswer,
    typeOther,
} from '../../shared/chat/questionAnswers';
import {ChatButton} from './ChatButton';

import type {ChatQuestionAnswerI, ChatQuestionI} from '../../shared/chat/chatTypes';

interface ChatQuestionFormProps {
    isDisabled: boolean;
    onAnswer: (answers: ChatQuestionAnswerI[]) => void;
    questions: ChatQuestionI[];
}

interface QuestionFieldProps {
    answer: ChatQuestionAnswerI;
    isDisabled: boolean;
    onChange: (answer: ChatQuestionAnswerI) => void;
    question: ChatQuestionI;
}

const QuestionField = ({answer, isDisabled, onChange, question}: QuestionFieldProps) => {
    const id = useId();

    const {header, multiple, options, text} = question;

    return (
        <fieldset className="flex min-w-0 flex-col gap-2" disabled={isDisabled}>
            <legend className="mb-2 text-sm break-words whitespace-pre-wrap">
                {header && <span className="block text-xs text-content-neutral-secondary">{header}</span>}

                {text}
            </legend>

            {options.map(({description, label}, index) => (
                <label className="flex items-start gap-2 text-sm" key={index}>
                    <input
                        checked={answer.optionIndexes.includes(index)}
                        className="mt-0.5 size-4 shrink-0"
                        name={id}
                        onChange={() => onChange(chooseOption(question, answer, index))}
                        type={multiple ? 'checkbox' : 'radio'}
                    />

                    <span className="min-w-0 break-words">
                        {label}

                        {description && (
                            <span className="block text-xs text-content-neutral-secondary">{description}</span>
                        )}
                    </span>
                </label>
            ))}

            <input
                aria-label={options.length > 0 ? 'Other answer' : 'Answer'}
                className="w-full rounded-md border border-stroke-neutral-secondary bg-transparent px-2 py-1.5 text-sm"
                maxLength={MAX_OTHER_LENGTH}
                onChange={({target}) => onChange(typeOther(question, answer, target.value))}
                placeholder={options.length > 0 ? 'Other answer' : 'Answer'}
                type="text"
                value={answer.other ?? ''}
            />
        </fieldset>
    );
};

export const ChatQuestionForm = ({isDisabled, onAnswer, questions}: ChatQuestionFormProps) => {
    const [answers, setAnswers] = useState(() => createEmptyAnswers(questions));

    const changeAnswer = (changedIndex: number, newAnswer: ChatQuestionAnswerI) =>
        setAnswers((currentAnswers) =>
            currentAnswers.map((answer, index) => (index === changedIndex ? newAnswer : answer))
        );

    return (
        <form className="flex flex-col gap-4" onSubmit={(event: FormEvent) => event.preventDefault()}>
            {questions.map((question, index) => (
                <QuestionField
                    answer={answers[index]}
                    isDisabled={isDisabled}
                    key={index}
                    onChange={(answer) => changeAnswer(index, answer)}
                    question={question}
                />
            ))}

            <div>
                <ChatButton
                    disabled={isDisabled || !hasAnswer(answers)}
                    label="Send answer"
                    onClick={() => onAnswer(answers)}
                    size="sm"
                />
            </div>
        </form>
    );
};

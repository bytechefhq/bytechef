import {
    type ChatDecisionType,
    type ChatQuestionAnswerI,
    type ChatQuestionI,
    type ChatRequestI,
    chooseOption,
    createEmptyAnswers,
    getClosedRequestText,
    getRequestNote,
    getRequestTitle,
    hasAnswer,
    MAX_OTHER_LENGTH,
    typeOther,
} from '@bytechef/app/chat';
import {ExternalLinkIcon} from 'lucide-react';
import {type FormEvent, useId, useLayoutEffect, useRef, useState} from 'react';

import {Button} from '@/components/ui/button';

interface ChatRequestProps {
    isAnswering: boolean;
    onAnswer: (requestId: string, decision: ChatDecisionType) => void;
    request: ChatRequestI;
}

const NO_ANSWER: ChatQuestionAnswerI = {optionIndexes: []};

const DATE_FORMAT = new Intl.DateTimeFormat(undefined, {dateStyle: 'medium', timeStyle: 'short'});

export function ChatRequest({isAnswering, onAnswer, request}: ChatRequestProps) {
    const cardRef = useRef<HTMLDivElement>(null);
    const isAnsweredHereRef = useRef(false);

    const {decider, description, expiresDate, formUrl, id, kind, needsForm, questions = [], state} = request;

    const closedText = getClosedRequestText(request);
    const note = getRequestNote(request);

    const isAnsweredHere = decider === 'PERSON' && !needsForm;

    const answer = (decision: ChatDecisionType) => {
        isAnsweredHereRef.current = true;

        onAnswer(id, decision);
    };

    useLayoutEffect(() => {
        if (isAnsweredHereRef.current && (state !== 'OPEN' || !isAnswering)) {
            cardRef.current?.focus();

            isAnsweredHereRef.current = false;
        }
    }, [isAnswering, state]);

    if (closedText) {
        return (
            <div className="text-xs break-words text-muted-foreground outline-none" ref={cardRef} tabIndex={-1}>
                {closedText}
            </div>
        );
    }

    return (
        <div
            aria-label={kind === 'APPROVAL' ? 'Approval' : 'Question'}
            className="flex flex-col gap-3 rounded-lg border p-4 text-sm outline-none"
            ref={cardRef}
            role="group"
            tabIndex={-1}
        >
            <div className="flex flex-col gap-1">
                <p className="font-medium break-words whitespace-pre-wrap">{getRequestTitle(request)}</p>

                {description && <p className="break-words whitespace-pre-wrap text-muted-foreground">{description}</p>}
            </div>

            {isAnsweredHere && kind === 'APPROVAL' && (
                <div className="flex gap-2">
                    <Button disabled={isAnswering} onClick={() => answer({approved: true})} size="sm" type="button">
                        Approve
                    </Button>

                    <Button
                        disabled={isAnswering}
                        onClick={() => answer({approved: false})}
                        size="sm"
                        type="button"
                        variant="outline"
                    >
                        Reject
                    </Button>
                </div>
            )}

            {isAnsweredHere && kind === 'QUESTION' && (
                <QuestionForm
                    isDisabled={isAnswering}
                    onAnswer={(answers) => answer({answers})}
                    questions={questions}
                />
            )}

            {note && <p className="text-muted-foreground">{note}</p>}

            {formUrl && (
                <Button asChild className="self-start" size="sm" variant="outline">
                    <a href={formUrl} rel="noopener noreferrer" target="_blank">
                        <ExternalLinkIcon aria-hidden />
                        Open the form
                    </a>
                </Button>
            )}

            {expiresDate && (
                <p className="text-xs text-muted-foreground">
                    {`Open until ${DATE_FORMAT.format(new Date(expiresDate))}`}
                </p>
            )}
        </div>
    );
}

interface QuestionFormProps {
    isDisabled: boolean;
    onAnswer: (answers: ChatQuestionAnswerI[]) => void;
    questions: ChatQuestionI[];
}

function QuestionForm({isDisabled, onAnswer, questions}: QuestionFormProps) {
    const [answers, setAnswers] = useState(() => createEmptyAnswers(questions));

    const changeAnswer = (changedIndex: number, newAnswer: ChatQuestionAnswerI) =>
        setAnswers((currentAnswers) =>
            currentAnswers.map((answer, index) => (index === changedIndex ? newAnswer : answer))
        );

    return (
        <form className="flex flex-col gap-4" onSubmit={(event: FormEvent) => event.preventDefault()}>
            {questions.map((question, index) => (
                <QuestionField
                    answer={answers[index] ?? NO_ANSWER}
                    isDisabled={isDisabled}
                    key={index}
                    onChange={(answer) => changeAnswer(index, answer)}
                    question={question}
                />
            ))}

            <div>
                <Button
                    disabled={isDisabled || !hasAnswer(answers)}
                    onClick={() => onAnswer(answers)}
                    size="sm"
                    type="button"
                >
                    Send answer
                </Button>
            </div>
        </form>
    );
}

interface QuestionFieldProps {
    answer: ChatQuestionAnswerI;
    isDisabled: boolean;
    onChange: (answer: ChatQuestionAnswerI) => void;
    question: ChatQuestionI;
}

function QuestionField({answer, isDisabled, onChange, question}: QuestionFieldProps) {
    const id = useId();

    const {header, multiple, options, text} = question;

    const otherLabel = options.length > 0 ? 'Other answer' : 'Answer';

    return (
        <fieldset className="flex min-w-0 flex-col gap-2" disabled={isDisabled}>
            <legend className="mb-2 text-sm break-words whitespace-pre-wrap">
                {header && <span className="block text-xs text-muted-foreground">{header}</span>}

                {text}
            </legend>

            {options.map(({description, label}, index) => (
                <label className="flex items-start gap-2 text-sm" key={index}>
                    <input
                        checked={answer.optionIndexes.includes(index)}
                        className="mt-0.5 size-4 shrink-0 accent-primary"
                        name={id}
                        onChange={() => onChange(chooseOption(question, answer, index))}
                        type={multiple ? 'checkbox' : 'radio'}
                    />

                    <span className="min-w-0 break-words">
                        {label}

                        {description && <span className="block text-xs text-muted-foreground">{description}</span>}
                    </span>
                </label>
            ))}

            <input
                aria-label={otherLabel}
                className="w-full rounded-md border bg-transparent px-2 py-1.5 text-base outline-none focus-visible:ring-2 focus-visible:ring-ring md:text-sm"
                maxLength={MAX_OTHER_LENGTH}
                onChange={({target}) => onChange(typeOther(question, answer, target.value))}
                placeholder={otherLabel}
                type="text"
                value={answer.other ?? ''}
            />
        </fieldset>
    );
}

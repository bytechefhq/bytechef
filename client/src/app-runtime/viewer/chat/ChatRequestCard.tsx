import {ExternalLinkIcon} from 'lucide-react';
import {useContext, useLayoutEffect, useRef} from 'react';

import {getClosedRequestText, getRequestNote, getRequestTitle} from '../../shared/chat/chatTexts';
import {ChatButton} from './ChatButton';
import {ChatQuestionForm} from './ChatQuestionForm';
import {ChatRequestContext} from './chatRequestContext';

import type {ChatDecisionType, ChatRequestI} from '../../shared/chat/chatTypes';

const DATE_FORMAT = new Intl.DateTimeFormat(undefined, {dateStyle: 'medium', timeStyle: 'short'});

export const ChatRequestCard = ({request}: {request: ChatRequestI}) => {
    const {isAnswering, onAnswer} = useContext(ChatRequestContext);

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
            <div
                className="text-xs break-words text-content-neutral-secondary outline-none"
                ref={cardRef}
                tabIndex={-1}
            >
                {closedText}
            </div>
        );
    }

    return (
        <div
            aria-label={kind === 'APPROVAL' ? 'Approval' : 'Question'}
            className="flex flex-col gap-3 rounded-lg border border-stroke-neutral-secondary p-4 text-sm outline-none"
            ref={cardRef}
            role="group"
            tabIndex={-1}
        >
            <div className="flex flex-col gap-1">
                <p className="font-medium break-words whitespace-pre-wrap">{getRequestTitle(request)}</p>

                {description && (
                    <p className="break-words whitespace-pre-wrap text-content-neutral-secondary">{description}</p>
                )}
            </div>

            {isAnsweredHere && kind === 'APPROVAL' && (
                <div className="flex gap-2">
                    <ChatButton
                        disabled={isAnswering}
                        label="Approve"
                        onClick={() => answer({approved: true})}
                        size="sm"
                    />

                    <ChatButton
                        disabled={isAnswering}
                        label="Reject"
                        onClick={() => answer({approved: false})}
                        size="sm"
                        variant="outline"
                    />
                </div>
            )}

            {isAnsweredHere && kind === 'QUESTION' && (
                <ChatQuestionForm
                    isDisabled={isAnswering}
                    onAnswer={(answers) => answer({answers})}
                    questions={questions}
                />
            )}

            {note && <p className="text-content-neutral-secondary">{note}</p>}

            {formUrl && (
                <ChatButton
                    className="self-start"
                    icon={<ExternalLinkIcon />}
                    label="Open the form"
                    onClick={() => window.open(formUrl, '_blank', 'noopener,noreferrer')}
                    role="link"
                    size="sm"
                    variant="outline"
                />
            )}

            {expiresDate && (
                <p className="text-xs text-content-neutral-secondary">
                    {`Open until ${DATE_FORMAT.format(new Date(expiresDate))}`}
                </p>
            )}
        </div>
    );
};

import {type ThreadMessageLike} from '@assistant-ui/react';
import {describe, expect, it} from 'vitest';

import {
    applyWorkflowApprovalDecisions,
    hasOpenWorkflowApproval,
    toApprovalRequestData,
    toApprovalRequestPart,
    toWorkflowApprovalDecision,
} from '../workflowApproval';

describe('toApprovalRequestData', () => {
    it('keeps the request kind of a question or a form', () => {
        expect(toApprovalRequestData({requestKind: 'QUESTION', resumeId: 'abc123'})?.requestKind).toBe('QUESTION');
        expect(toApprovalRequestData({requestKind: 'FORM', resumeId: 'abc123'})?.requestKind).toBe('FORM');
    });

    it('leaves the request kind unset for an approval', () => {
        expect(toApprovalRequestData({resumeId: 'abc123'})?.requestKind).toBeUndefined();
        expect(toApprovalRequestData({requestKind: 7, resumeId: 'abc123'})?.requestKind).toBeUndefined();
    });

    it('still refuses a request without a resume id', () => {
        expect(toApprovalRequestData({requestKind: 'FORM'})).toBeNull();
    });
});

describe('an answered form', () => {
    it('is read from the history next to a decision', () => {
        expect(toWorkflowApprovalDecision({answered: true, resumeId: 'abc123'})).toEqual({
            answered: true,
            resumeId: 'abc123',
        });
        expect(toWorkflowApprovalDecision({approved: false, resumeId: 'abc123'})).toEqual({
            approved: false,
            resumeId: 'abc123',
        });
        expect(toWorkflowApprovalDecision({resumeId: 'abc123'})).toBeNull();
        expect(toWorkflowApprovalDecision({answered: true})).toBeNull();
    });

    it('closes the request without a decision', () => {
        const messages = [
            {
                content: [toApprovalRequestPart(toApprovalRequestData({requestKind: 'FORM', resumeId: 'abc123'})!)],
                role: 'assistant',
            },
        ] as ThreadMessageLike[];

        expect(hasOpenWorkflowApproval(messages, 0)).toBe(true);

        const answeredMessages = applyWorkflowApprovalDecisions(messages, [{answered: true, resumeId: 'abc123'}]);

        expect(hasOpenWorkflowApproval(answeredMessages, 0)).toBe(false);
        expect(answeredMessages[0].content).toMatchObject([{data: {answered: true, requestKind: 'FORM'}}]);
    });
});

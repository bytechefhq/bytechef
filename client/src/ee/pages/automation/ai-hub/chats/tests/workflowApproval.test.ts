import {type ThreadMessageLike} from '@assistant-ui/react';
import {describe, expect, it} from 'vitest';

import {
    applyWorkflowApprovalDecisions,
    getUndecidedWorkflowApprovalIds,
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

    it('keeps whether the others were asked', () => {
        expect(toApprovalRequestData({respondentsAsked: true, resumeId: 'abc123'})?.respondentsAsked).toBe(true);
        expect(toApprovalRequestData({respondentsAsked: false, resumeId: 'abc123'})?.respondentsAsked).toBe(false);
        expect(toApprovalRequestData({resumeId: 'abc123'})?.respondentsAsked).toBeUndefined();
        expect(toApprovalRequestData({respondentsAsked: 'true', resumeId: 'abc123'})?.respondentsAsked).toBeUndefined();
    });

    it('keeps where a request that did not come to the chat was asked', () => {
        expect(toApprovalRequestData({askedIn: 'APPROVAL_TASKS', resumeId: 'abc123'})?.askedIn).toBe('APPROVAL_TASKS');
        expect(toApprovalRequestData({askedIn: 'ELSEWHERE', resumeId: 'abc123'})?.askedIn).toBe('ELSEWHERE');
        expect(toApprovalRequestData({askedIn: 'SOMEWHERE', resumeId: 'abc123'})?.askedIn).toBeUndefined();
        expect(toApprovalRequestData({resumeId: 'abc123'})?.askedIn).toBeUndefined();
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

describe('a request that was closed elsewhere', () => {
    const toMessages = (...requests: Record<string, unknown>[]) =>
        requests.map((request) => ({
            content: [{data: {kind: 'approval-request', ...request}, type: 'data-approval-request'}],
            role: 'assistant',
        })) as unknown as ThreadMessageLike[];

    it('reads a closed decision', () => {
        expect(toWorkflowApprovalDecision({closed: true, resumeId: 'abc123'})).toEqual({
            closed: true,
            resumeId: 'abc123',
        });
        expect(toWorkflowApprovalDecision({closed: true, closedRun: 'ENDED', resumeId: 'abc123'})).toEqual({
            closed: true,
            closedRun: 'ENDED',
            resumeId: 'abc123',
        });
        expect(toWorkflowApprovalDecision({closed: true, closedRun: 'LOST', resumeId: 'abc123'})).toEqual({
            closed: true,
            resumeId: 'abc123',
        });
        expect(toWorkflowApprovalDecision({closed: false, resumeId: 'abc123'})).toBeNull();
    });

    it('lists expired and working requests as undecided, closed ones not', () => {
        const messages = toMessages(
            {resumeId: 'open'},
            {expiresAt: '2020-01-01T00:00:00Z', resumeId: 'expired'},
            {resumeId: 'working', working: true},
            {closed: true, resumeId: 'closed'},
            {answered: true, resumeId: 'answered'},
            {approved: false, resumeId: 'discarded'}
        );

        expect(getUndecidedWorkflowApprovalIds([...messages, {content: 'Hello', role: 'assistant'}])).toEqual([
            'open',
            'expired',
            'working',
        ]);
    });

    it('does not count a closed or working request as open', () => {
        expect(hasOpenWorkflowApproval(toMessages({closed: true, resumeId: 'abc123'}), 0)).toBe(false);
        expect(hasOpenWorkflowApproval(toMessages({resumeId: 'abc123', working: true}), 0)).toBe(false);
        expect(hasOpenWorkflowApproval(toMessages({resumeId: 'abc123'}), 0)).toBe(true);
    });
});

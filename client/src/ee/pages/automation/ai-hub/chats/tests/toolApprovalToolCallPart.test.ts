import {type ThreadMessageLike} from '@assistant-ui/react';
import {describe, expect, it} from 'vitest';

import {projectToolApprovalParts, toToolApproval} from '../toolApprovalToolCallPart';

const approvalMessage = (data: Record<string, unknown>): ThreadMessageLike =>
    ({
        content: [
            {text: 'I need your approval.', type: 'text'},
            {
                data: {
                    approvalId: 7,
                    arguments: {name: 'Old'},
                    awaitingApproval: true,
                    componentName: 'slack',
                    kind: 'tool-approval-request',
                    toolName: 'deleteWorkflow',
                    ...data,
                },
                type: 'data-tool-approval-request',
            },
        ],
        role: 'assistant',
    }) as ThreadMessageLike;

describe('toToolApproval', () => {
    it.each([
        [undefined, {id: '7'}],
        ['PENDING', {id: '7'}],
        ['APPROVED', {approved: true, id: '7'}],
        ['FAILED', {approved: true, id: '7'}],
        ['REJECTED', {approved: false, id: '7'}],
        ['EXPIRED', {id: '7', resolution: 'expired'}],
        ['SUPERSEDED', {id: '7', resolution: 'cancelled'}],
    ])('maps %s to the library approval state', (status, expected) => {
        expect(toToolApproval(7, status)).toEqual(expected);
    });
});

describe('projectToolApprovalParts', () => {
    it('turns an approval data part into a tool-call part carrying the approval', () => {
        const [message] = projectToolApprovalParts([approvalMessage({})]);
        const parts = message.content as unknown as Array<Record<string, unknown>>;

        expect(parts[0]).toEqual({text: 'I need your approval.', type: 'text'});
        expect(parts[1]).toEqual({
            approval: {id: '7'},
            args: {name: 'Old'},
            argsText: '{"name":"Old"}',
            artifact: {
                componentName: 'slack',
                executionError: undefined,
                kind: 'tool-approval',
                resolutionNote: undefined,
                resolvedBy: undefined,
                resolvedStatus: undefined,
            },
            toolCallId: 'tool-approval-7',
            toolName: 'deleteWorkflow',
            type: 'tool-call',
        });
    });

    it('carries the resolved status and note into the approval and artifact', () => {
        const [message] = projectToolApprovalParts([
            approvalMessage({resolutionNote: 'Already approved elsewhere.', resolvedStatus: 'APPROVED'}),
        ]);
        const part = (message.content as unknown as Array<Record<string, unknown>>)[1];

        expect(part.approval).toEqual({approved: true, id: '7'});
        expect(part.artifact).toMatchObject({
            resolutionNote: 'Already approved elsewhere.',
            resolvedStatus: 'APPROVED',
        });
    });

    it('returns the same array when no message carries an approval', () => {
        const messages: ThreadMessageLike[] = [
            {content: 'hi', role: 'user'},
            {content: [{text: 'hello', type: 'text'}], role: 'assistant'},
        ];

        expect(projectToolApprovalParts(messages)).toBe(messages);
    });
});

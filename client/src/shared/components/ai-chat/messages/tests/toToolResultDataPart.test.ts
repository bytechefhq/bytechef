import {describe, expect, it, vi} from 'vitest';

import {toToolResultDataPart} from '../toToolResultDataPart';

describe('toToolResultDataPart', () => {
    it('maps select-property-option (selectPropertyOption + selectTriggerPropertyOption)', () => {
        const payload = JSON.stringify({
            componentName: 'slack',
            kind: 'select-property-option',
            options: [{label: 'general', value: 'C1'}],
            propertyName: 'channel',
            truncated: false,
        });

        const a = toToolResultDataPart('selectPropertyOption', payload);
        const b = toToolResultDataPart('selectTriggerPropertyOption', payload);

        expect(a?.ok).toBe(true);
        expect(b?.ok).toBe(true);

        if (a?.ok) {
            expect(a.type).toBe('data-select-property-option');
            expect(a.data).toEqual({
                componentName: 'slack',
                kind: 'select-property-option',
                options: [{label: 'general', value: 'C1'}],
                propertyName: 'channel',
                truncated: false,
            });
        }
    });

    it('maps select-property-option for selectClusterElementPropertyOption', () => {
        const result = toToolResultDataPart(
            'selectClusterElementPropertyOption',
            JSON.stringify({
                awaitingAnswer: true,
                componentName: 'knowledgeBase',
                kind: 'select-property-option',
                options: [{label: 'Product docs', value: 12}],
                propertyName: 'knowledgeBaseId',
                truncated: false,
            })
        );

        expect(result?.ok).toBe(true);

        if (result?.ok) {
            expect(result.type).toBe('data-select-property-option');
            expect(result.data).toEqual({
                componentName: 'knowledgeBase',
                kind: 'select-property-option',
                options: [{label: 'Product docs', value: 12}],
                propertyName: 'knowledgeBaseId',
                truncated: false,
            });
        }
    });

    it('returns an error result when selectClusterElementPropertyOption returns a failure envelope', () => {
        const result = toToolResultDataPart(
            'selectClusterElementPropertyOption',
            JSON.stringify({clusterElementName: 'rag', error: 'cluster_element_not_found', valid: ['vectorStore']})
        );

        expect(result?.ok).toBe(false);

        if (result && !result.ok) {
            expect(result.toolName).toBe('selectClusterElementPropertyOption');
        }
    });

    it('maps select-connection', () => {
        const r = toToolResultDataPart(
            'selectConnection',
            JSON.stringify({componentLabel: 'Slack', componentName: 'slack', kind: 'select-connection'})
        );

        expect(r?.ok).toBe(true);

        if (r?.ok) {
            expect(r.type).toBe('data-select-connection');
            expect(r.data).toEqual({
                componentLabel: 'Slack',
                componentName: 'slack',
                kind: 'select-connection',
            });
        }
    });

    it('maps ask-user-question', () => {
        const r = toToolResultDataPart(
            'askUserQuestion',
            JSON.stringify({
                awaitingAnswer: true,
                kind: 'ask-user-question',
                questions: [{multiSelect: false, options: [], question: 'Q?'}],
            })
        );

        expect(r?.ok).toBe(true);

        if (r?.ok) {
            expect(r.type).toBe('data-ask-user-question');
            expect(r.data).toEqual({
                awaitingAnswer: true,
                kind: 'ask-user-question',
                questions: [{multiSelect: false, options: [], question: 'Q?'}],
            });
        }
    });

    it('maps create-connection', () => {
        const r = toToolResultDataPart(
            'createConnection',
            JSON.stringify({
                cardId: 'card-1',
                componentLabel: 'Slack',
                componentName: 'slack',
                kind: 'create-connection',
                suggestedName: 'My Slack',
            })
        );

        expect(r?.ok).toBe(true);

        if (r?.ok) {
            expect(r.type).toBe('data-create-connection');
            expect(r.data).toEqual({
                cardId: 'card-1',
                componentLabel: 'Slack',
                componentName: 'slack',
                kind: 'create-connection',
                suggestedName: 'My Slack',
            });
        }
    });

    it('returns an error result for a malformed payload (unparseable JSON)', () => {
        const r = toToolResultDataPart('selectPropertyOption', 'not json{');

        expect(r?.ok).toBe(false);

        if (r && !r.ok) {
            expect(r.toolName).toBe('selectPropertyOption');
            expect(r.errorMessage).toMatch(/unparseable/i);
        }
    });

    it('returns an error result when kind is wrong for selectConnection', () => {
        const r = toToolResultDataPart('selectConnection', JSON.stringify({componentName: 'slack', kind: 'nope'}));

        expect(r?.ok).toBe(false);

        if (r && !r.ok) {
            expect(r.toolName).toBe('selectConnection');
            expect(r.errorMessage).toMatch(/malformed/i);
        }
    });

    it('returns an error result when options is missing for selectPropertyOption', () => {
        const r = toToolResultDataPart(
            'selectPropertyOption',
            JSON.stringify({componentName: 'slack', kind: 'select-property-option', propertyName: 'channel'})
        );

        expect(r?.ok).toBe(false);

        if (r && !r.ok) {
            expect(r.errorMessage).toMatch(/malformed/i);
        }
    });

    it('returns an error result when questions is missing for askUserQuestion', () => {
        const r = toToolResultDataPart('askUserQuestion', JSON.stringify({kind: 'ask-user-question'}));

        expect(r?.ok).toBe(false);

        if (r && !r.ok) {
            expect(r.errorMessage).toMatch(/malformed/i);
        }
    });

    it('returns an error result when kind is missing for createConnection', () => {
        const r = toToolResultDataPart(
            'createConnection',
            JSON.stringify({componentLabel: 'Slack', componentName: 'slack'})
        );

        expect(r?.ok).toBe(false);

        if (r && !r.ok) {
            expect(r.toolName).toBe('createConnection');
            expect(r.errorMessage).toMatch(/malformed/i);
        }
    });

    it('returns undefined for an unhandled tool name', () => {
        expect(toToolResultDataPart('someOtherTool', '{}')).toBeUndefined();
    });

    it('returns undefined for openFileTab (not an interactive tool)', () => {
        expect(
            toToolResultDataPart('openFileTab', JSON.stringify({fileId: '1', name: 'f', opened: true}))
        ).toBeUndefined();
    });

    it('maps a delegate tool result whose payload kind is ask-user-question', () => {
        const result = toToolResultDataPart(
            'buildWorkflow',
            JSON.stringify({
                awaitingAnswer: true,
                kind: 'ask-user-question',
                questions: [{multiSelect: false, options: [], question: 'Q?'}],
            })
        );

        expect(result).toMatchObject({ok: true, type: 'data-ask-user-question'});
    });

    it('leaves a brace-prefixed non-JSON result to the generic fallback without warning', () => {
        const warnSpy = vi.spyOn(console, 'warn');

        expect(toToolResultDataPart('someTool', '{not json')).toBeUndefined();
        expect(warnSpy).not.toHaveBeenCalled();

        warnSpy.mockRestore();
    });

    it('ignores a JSON result with an unknown kind', () => {
        expect(toToolResultDataPart('someTool', JSON.stringify({kind: 'something-else'}))).toBeUndefined();
    });

    it('maps a tool-approval-request payload from any tool name', () => {
        const result = toToolResultDataPart(
            'sendEmail',
            JSON.stringify({
                approvalId: 42,
                arguments: {to: 'a@b.c'},
                awaitingApproval: true,
                kind: 'tool-approval-request',
                toolName: 'sendEmail',
            })
        );

        expect(result).toEqual({
            data: {
                approvalId: 42,
                arguments: {to: 'a@b.c'},
                awaitingApproval: true,
                kind: 'tool-approval-request',
                toolName: 'sendEmail',
            },
            ok: true,
            type: 'data-tool-approval-request',
        });
    });

    it('keeps the component name of a component tool approval request', () => {
        const result = toToolResultDataPart(
            'slack_sendMessage',
            JSON.stringify({
                approvalId: 7,
                arguments: {},
                awaitingApproval: true,
                componentName: 'slack',
                kind: 'tool-approval-request',
                toolName: 'slack_sendMessage',
            })
        );

        expect(result).toMatchObject({data: {componentName: 'slack', toolName: 'slack_sendMessage'}});
    });

    it('leaves a tool-approval-request payload without a numeric approvalId undefined', () => {
        expect(
            toToolResultDataPart(
                'sendEmail',
                JSON.stringify({approvalId: 'abc', kind: 'tool-approval-request', toolName: 'sendEmail'})
            )
        ).toBeUndefined();
    });

    it('maps a reportProblem result and leaves out the link and the next step', () => {
        const report = {
            additionalContext: 'Edition: CE',
            description: 'Request: add a step',
            expectedResult: 'Column B',
            kind: 'problem-report',
            operatingSystem: 'Linux amd64',
            stepsToReproduce: '1. Create a workflow',
            title: 'Wrong column',
            version: '1.2.3',
        };

        expect(
            toToolResultDataPart('reportProblem', JSON.stringify({...report, issueUrl: null, nextStep: 'Review it'}))
        ).toEqual({data: report, ok: true, type: 'data-problem-report'});
    });

    it('rejects a malformed reportProblem result', () => {
        expect(
            toToolResultDataPart('reportProblem', JSON.stringify({kind: 'problem-report', title: 'Wrong column'}))?.ok
        ).toBe(false);
    });

    it('maps a building rule suggestion', () => {
        const result = toToolResultDataPart(
            'suggestBuildingRule',
            JSON.stringify({
                kind: 'building-rule-suggestion',
                nextStep: 'Wait for the user.',
                projectId: 5,
                scope: 'PROJECT',
                suggestionId: 'suggestion-1',
                text: 'Post errors to #alerts',
            })
        );

        expect(result).toEqual({
            data: {
                kind: 'building-rule-suggestion',
                projectId: 5,
                scope: 'PROJECT',
                suggestionId: 'suggestion-1',
                text: 'Post errors to #alerts',
            },
            ok: true,
            type: 'data-building-rule-suggestion',
        });
    });

    it('refuses a building rule suggestion without a text', () => {
        const result = toToolResultDataPart('suggestBuildingRule', JSON.stringify({kind: 'building-rule-suggestion'}));

        expect(result?.ok).toBe(false);
    });
});

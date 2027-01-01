/**
 * Surface-agnostic mapper for interactive tool-result payloads, reusable across any chat surface (AI Hub,
 * Copilot, etc.). Returns:
 *   - `{ok: true, data, type}` — payload parsed and validated successfully.
 *   - `{ok: false, errorMessage, toolName}` — payload unparseable or failed kind/shape validation.
 *   - `undefined` — `toolCallName` is not one of the interactive tool names handled here.
 */

export type ToolResultDataPartType =
    {data: Record<string, unknown>; ok: true; type: string} | {errorMessage: string; ok: false; toolName: string};

export const parseJson = <T>(content: string, contextLabel: string): T | null => {
    try {
        return JSON.parse(content) as T;
    } catch (parseError) {
        console.warn('Failed to parse tool-result JSON', {
            context: contextLabel,
            len: content.length,
            message: parseError instanceof Error ? parseError.message : String(parseError),
            sample: content.slice(0, 80),
        });

        return null;
    }
};

interface CreateConnectionResultI {
    cardId?: string;
    componentLabel: string;
    componentName: string;
    kind: 'create-connection';
    suggestedName?: string;
}

interface SelectConnectionResultI {
    componentLabel: string;
    componentName: string;
    kind: 'select-connection';
}

interface SelectPropertyOptionResultI {
    componentName: string;
    kind: 'select-property-option';
    options: Array<{label: string; value: number | string}>;
    propertyName: string;
    truncated?: boolean;
}

interface ToolApprovalRequestResultI {
    approvalId: number;
    arguments: Record<string, unknown>;
    awaitingApproval: boolean;
    componentName?: string | null;
    kind: 'tool-approval-request';
    toolName: string;
}

interface AskUserQuestionResultI {
    answerFormat?: string;
    awaitingAnswer?: boolean;
    kind: 'ask-user-question';
    questions: Array<{
        header?: string;
        multiSelect: boolean;
        options: Array<{description?: string; label: string}>;
        question: string;
    }>;
}

interface BuildingRuleSuggestionResultI {
    kind: 'building-rule-suggestion';
    projectId?: number | null;
    scope: string;
    suggestionId: string;
    text: string;
}

interface ProblemReportResultI {
    additionalContext: string;
    description: string;
    expectedResult: string;
    kind: 'problem-report';
    operatingSystem: string;
    stepsToReproduce: string;
    title: string;
    version: string;
}

const PROBLEM_REPORT_TEXT_FIELDS: Array<keyof ProblemReportResultI> = [
    'additionalContext',
    'description',
    'expectedResult',
    'operatingSystem',
    'stepsToReproduce',
    'title',
    'version',
];

export function toToolResultDataPart(toolCallName: string, eventContent: string): ToolResultDataPartType | undefined {
    if (toolCallName === 'createConnection') {
        const parsed = parseJson<CreateConnectionResultI>(eventContent, 'createConnection result');

        if (!parsed || parsed.kind !== 'create-connection' || !parsed.componentName) {
            const errorMessage = !parsed
                ? 'createConnection returned an unparseable payload'
                : 'createConnection returned a malformed payload (missing kind or componentName)';

            return {errorMessage, ok: false, toolName: 'createConnection'};
        }

        return {
            data: {
                cardId: parsed.cardId,
                componentLabel: parsed.componentLabel,
                componentName: parsed.componentName,
                kind: parsed.kind,
                suggestedName: parsed.suggestedName,
            },
            ok: true,
            type: 'data-create-connection',
        };
    }

    if (toolCallName === 'selectConnection') {
        const parsed = parseJson<SelectConnectionResultI>(eventContent, 'selectConnection result');

        if (!parsed || parsed.kind !== 'select-connection' || !parsed.componentName) {
            const errorMessage = !parsed
                ? 'selectConnection returned an unparseable payload'
                : 'selectConnection returned a malformed payload (missing kind or componentName)';

            return {errorMessage, ok: false, toolName: 'selectConnection'};
        }

        return {
            data: {
                componentLabel: parsed.componentLabel,
                componentName: parsed.componentName,
                kind: parsed.kind,
            },
            ok: true,
            type: 'data-select-connection',
        };
    }

    if (
        toolCallName === 'selectPropertyOption' ||
        toolCallName === 'selectTriggerPropertyOption' ||
        toolCallName === 'selectClusterElementPropertyOption'
    ) {
        const parsed = parseJson<SelectPropertyOptionResultI>(eventContent, 'selectPropertyOption result');

        if (!parsed || parsed.kind !== 'select-property-option' || !Array.isArray(parsed.options)) {
            const errorMessage = !parsed
                ? 'selectPropertyOption returned an unparseable payload'
                : 'selectPropertyOption returned a malformed payload (missing kind or options)';

            return {errorMessage, ok: false, toolName: toolCallName};
        }

        return {
            data: {
                componentName: parsed.componentName,
                kind: parsed.kind,
                options: parsed.options,
                propertyName: parsed.propertyName,
                truncated: parsed.truncated,
            },
            ok: true,
            type: 'data-select-property-option',
        };
    }

    if (toolCallName === 'reportProblem') {
        const parsed = parseJson<ProblemReportResultI>(eventContent, 'reportProblem result');

        if (
            !parsed ||
            parsed.kind !== 'problem-report' ||
            PROBLEM_REPORT_TEXT_FIELDS.some((fieldName) => typeof parsed[fieldName] !== 'string')
        ) {
            const errorMessage = !parsed
                ? 'reportProblem returned an unparseable payload'
                : 'reportProblem returned a malformed payload (missing kind or a text field)';

            return {errorMessage, ok: false, toolName: 'reportProblem'};
        }

        return {
            data: {
                additionalContext: parsed.additionalContext,
                description: parsed.description,
                expectedResult: parsed.expectedResult,
                kind: parsed.kind,
                operatingSystem: parsed.operatingSystem,
                stepsToReproduce: parsed.stepsToReproduce,
                title: parsed.title,
                version: parsed.version,
            },
            ok: true,
            type: 'data-problem-report',
        };
    }

    if (toolCallName === 'suggestBuildingRule') {
        const parsed = parseJson<BuildingRuleSuggestionResultI>(eventContent, 'suggestBuildingRule result');

        if (!parsed || parsed.kind !== 'building-rule-suggestion' || typeof parsed.text !== 'string') {
            const errorMessage = !parsed
                ? 'suggestBuildingRule returned an unparseable payload'
                : 'suggestBuildingRule returned a malformed payload (missing kind or text)';

            return {errorMessage, ok: false, toolName: 'suggestBuildingRule'};
        }

        return {
            data: {
                kind: parsed.kind,
                projectId: parsed.projectId ?? undefined,
                scope: parsed.scope,
                suggestionId: parsed.suggestionId,
                text: parsed.text,
            },
            ok: true,
            type: 'data-building-rule-suggestion',
        };
    }

    if (toolCallName === 'askUserQuestion') {
        return toAskUserQuestionDataPart(eventContent, toolCallName);
    }

    const fallbackKind = readPayloadKind(eventContent);

    if (fallbackKind === 'ask-user-question') {
        return toAskUserQuestionDataPart(eventContent, toolCallName);
    }

    if (fallbackKind === 'tool-approval-request') {
        const payload = parseJson<ToolApprovalRequestResultI>(eventContent, 'tool-approval-request');

        if (payload && typeof payload.approvalId === 'number') {
            return {
                data: {
                    approvalId: payload.approvalId,
                    arguments: payload.arguments,
                    awaitingApproval: payload.awaitingApproval,
                    componentName: payload.componentName,
                    kind: payload.kind,
                    toolName: payload.toolName,
                },
                ok: true,
                type: 'data-tool-approval-request',
            };
        }
    }

    return undefined;
}

function toAskUserQuestionDataPart(eventContent: string, toolName: string): ToolResultDataPartType {
    const parsed = parseJson<AskUserQuestionResultI>(eventContent, `${toolName} result`);

    if (!parsed || parsed.kind !== 'ask-user-question' || !Array.isArray(parsed.questions)) {
        const errorMessage = !parsed
            ? 'askUserQuestion returned an unparseable payload'
            : 'askUserQuestion returned a malformed payload (missing kind or questions)';

        return {errorMessage, ok: false, toolName};
    }

    return {
        data: {
            ...(parsed.answerFormat === 'plain' ? {answerFormat: 'plain' as const} : {}),
            awaitingAnswer: parsed.awaitingAnswer,
            kind: parsed.kind,
            questions: parsed.questions,
        },
        ok: true,
        type: 'data-ask-user-question',
    };
}

function readPayloadKind(eventContent: string): string | undefined {
    if (!eventContent.trimStart().startsWith('{')) {
        return undefined;
    }

    try {
        const parsed: unknown = JSON.parse(eventContent);

        if (typeof parsed !== 'object' || parsed === null) {
            return undefined;
        }

        const kind = (parsed as {kind?: unknown}).kind;

        return typeof kind === 'string' ? kind : undefined;
    } catch {
        return undefined;
    }
}

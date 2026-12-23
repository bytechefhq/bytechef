import {readFileSync} from 'fs';
import {join} from 'path';

import {type ChatRequestI, type ScriptedHubModelI, startScriptedHubModel} from './scriptedHubModel';
import {type ScriptedToolCallI} from './scriptedModel';

const APPS_DIRECTORY = join(__dirname, '../fixtures/apps');

const CURRENT_VALUES = {
    appId: /"appId":(\d+)/g,
    projectDeploymentId: /"projectDeploymentId":(\d+)/g,
    projectId: /"projectId":(\d+)/g,
    projectVersion: /"publishedVersion":(\d+)/g,
    sourceSha256: /"sourceSha256":"([0-9a-f]{64})"/g,
};

const FIRST_HEADING = 'title="Equipment requests"';

const PREVIEW_TOOL_NAME = 'getByteChefAppPreviewErrors';

const PUBLISH_TOOL_NAME = 'publishProjectWithApps';

const TURN_END = 'Done.';

type AnswerType = ScriptedToolCallI[] | string;

export type RehearsalType = 'corrected' | 'recorded';

export interface RehearsedRequestI {
    answer: AnswerType;
    lastMessage: string;
    offeredToolNames: string[];
}

export interface RecordedAssistantI {
    model: ScriptedHubModelI;
    requests: RehearsedRequestI[];
}

const readFixture = (fileName: string) => readFileSync(join(APPS_DIRECTORY, fileName), 'utf-8');

const hasCall = (answer: AnswerType, toolName: string) =>
    typeof answer !== 'string' && answer.some(({name}) => name === toolName);

const readAnswers = (rehearsal: RehearsalType): AnswerType[] => {
    const recordedCalls = JSON.parse(readFixture('equipmentRequestsCalls.json')) as ScriptedToolCallI[][];

    return recordedCalls
        .filter((calls) => rehearsal === 'recorded' || !hasCall(calls, PUBLISH_TOOL_NAME))
        .flatMap((calls): AnswerType[] => (hasCall(calls, PREVIEW_TOOL_NAME) ? [calls, TURN_END] : [calls]));
};

export async function startRecordedAssistant(
    rehearsal: RehearsalType,
    workspaceId: string
): Promise<RecordedAssistantI> {
    const answers = readAnswers(rehearsal);
    const requests: RehearsedRequestI[] = [];
    const values: Record<string, string> = {workspaceId};

    const screenAnswers = [
        readFixture('equipmentRequestsPage.tsx.txt'),
        readFixture('equipmentRequestsPage.tsx.txt').replace(FIRST_HEADING, 'title="Equipment desk"'),
    ].flatMap((source): AnswerType[] => [
        [{arguments: {}, name: 'getAppContext'}],
        [{arguments: {source}, name: 'saveAppSource'}],
        'The page is saved.',
    ]);

    let publishArguments: ScriptedToolCallI['arguments'] | undefined;

    const withCurrentValues = ({arguments: toolArguments, name}: ScriptedToolCallI): ScriptedToolCallI => ({
        arguments: Object.fromEntries(
            Object.entries(toolArguments).map(([key, value]) => {
                const currentValue = values[key] ?? value;

                return [key, typeof value === 'number' ? Number(currentValue) : currentValue];
            })
        ),
        name,
    });

    const answerScreenRequest = (): AnswerType => {
        const answer = screenAnswers.shift() ?? TURN_END;

        if (!hasCall(answer, 'saveAppSource') || !values.sourceSha256) {
            return answer;
        }

        const [{arguments: toolArguments, name}] = answer as ScriptedToolCallI[];

        return [{arguments: {...toolArguments, expectedSha256: values.sourceSha256}, name}];
    };

    const answerAfterRecording = (lastMessage: string): AnswerType => {
        if (publishArguments && lastMessage.includes('unreadKeys')) {
            return [{arguments: publishArguments, name: PUBLISH_TOOL_NAME}];
        }

        if (lastMessage.includes('"development":"NOT_DEPLOYED"')) {
            return [
                {
                    arguments: {
                        environment: 'DEVELOPMENT',
                        projectId: Number(values.projectId),
                        projectVersion: Number(values.projectVersion),
                    },
                    name: 'createProjectDeployment',
                },
            ];
        }

        return lastMessage.includes('Tool: createProjectDeployment') && !lastMessage.includes('"workflows":[]')
            ? [
                  {
                      arguments: {enabled: true, projectDeploymentId: Number(values.projectDeploymentId)},
                      name: 'toggleProjectDeployment',
                  },
              ]
            : TURN_END;
    };

    const answerRequest = ({messages, tools}: ChatRequestI): AnswerType => {
        const offeredToolNames = (tools ?? []).map((tool) => tool.function.name);

        for (const {content} of messages.filter(({role}) => role !== 'system')) {
            for (const [name, pattern] of Object.entries(CURRENT_VALUES)) {
                const currentValue = [...(content ?? '').matchAll(pattern)].at(-1)?.[1];

                if (currentValue) {
                    values[name] = currentValue;
                }
            }
        }

        const lastMessage = messages.at(-1)?.content ?? '';

        if (lastMessage.startsWith('{') && lastMessage.includes('"publishArguments":')) {
            publishArguments = JSON.parse(lastMessage).publishArguments;
        }

        const nextAnswer = offeredToolNames.includes('saveAppSource')
            ? answerScreenRequest()
            : (answers.shift() ?? answerAfterRecording(lastMessage));

        const answer = typeof nextAnswer === 'string' ? nextAnswer : nextAnswer.map(withCurrentValues);

        requests.push({answer, lastMessage, offeredToolNames});

        return answer;
    };

    return {model: await startScriptedHubModel(answerRequest), requests};
}

import {
    parseAppChangeArguments,
    parseCreateArguments,
    parsePublishArguments,
    parseUpdateArguments,
} from '@/ee/pages/automation/ai-hub/messages/toolApprovalArguments';
import {describe, expect, it} from 'vitest';

import examples from './toolApprovalArguments.json';

const PARSERS: Record<string, (args: Record<string, unknown>) => unknown> = {
    createByteChefApp: parseCreateArguments,
    publishProjectWithApps: parsePublishArguments,
    requestByteChefAppChange: parseAppChangeArguments,
    updateByteChefAppPlan: parseUpdateArguments,
};

describe('toolApprovalArguments', () => {
    it.each(examples.map((example) => [example.tool, example.name, example] as const))(
        'reads for %s exactly what the server lets through: %s',
        (_tool, _name, example) => {
            const parsedArguments = PARSERS[example.tool](JSON.parse(example.arguments));

            expect(parsedArguments !== undefined).toBe(example.problem === null);
        }
    );
});

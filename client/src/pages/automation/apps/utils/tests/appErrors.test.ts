import {ResponseError} from '@/shared/middleware/automation/configuration';
import {describe, expect, it} from 'vitest';

import {isAppPublishRefusal} from '../appErrors';

const toError = (body: Record<string, unknown>) => new ResponseError(new Response(JSON.stringify(body), {status: 409}));

describe('isAppPublishRefusal', () => {
    it.each([180, 119, 191])('takes the App error %i for a refusal', async (errorKey) => {
        expect(await isAppPublishRefusal(toError({entityClass: 'App', errorKey}))).toBe(true);
    });

    it('takes no other error for one', async () => {
        expect(await isAppPublishRefusal(toError({entityClass: 'App', errorKey: 174}))).toBe(false);
        expect(await isAppPublishRefusal(toError({entityClass: 'Project', errorKey: 191}))).toBe(false);
        expect(await isAppPublishRefusal(new Error('down'))).toBe(false);
    });
});

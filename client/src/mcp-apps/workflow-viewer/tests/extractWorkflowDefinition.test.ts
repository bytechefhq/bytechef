import {describe, expect, it} from 'vitest';

import {extractWorkflowDefinition} from '../extractWorkflowDefinition';

describe('extractWorkflowDefinition', () => {
    it('reads a definition given as an object or a JSON string', () => {
        expect(extractWorkflowDefinition({definition: {label: 'Object'}})).toEqual({label: 'Object'});
        expect(extractWorkflowDefinition({definition: '{"label":"String"}'})).toEqual({label: 'String'});
    });

    it('rejects a missing or malformed definition', () => {
        expect(extractWorkflowDefinition(undefined)).toBeUndefined();
        expect(extractWorkflowDefinition({definition: '{not json'})).toBeUndefined();
        expect(extractWorkflowDefinition({other: true})).toBeUndefined();
    });
});

import {getOriginCommandId} from '@/shared/command-bar/getOriginCommandId';
import {describe, expect, it} from 'vitest';

describe('getOriginCommandId', () => {
    it('maps a search result recent to the command that opened its search', () => {
        expect(getOriginCommandId('resource.WORKFLOW.2')).toBe('resource.open.WORKFLOW');
        expect(getOriginCommandId('resource.DATA_TABLE.9')).toBe('resource.open.DATA_TABLE');
    });

    it('keeps the id of any other command', () => {
        expect(getOriginCommandId('create.project')).toBe('create.project');
        expect(getOriginCommandId('navigation./automation/projects')).toBe('navigation./automation/projects');
        expect(getOriginCommandId('resource.open.WORKFLOW')).toBe('resource.open.WORKFLOW');
    });
});

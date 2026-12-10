import {
    parseReferencedResourcesJson,
    toReferencedResources,
} from '@/ee/pages/automation/ai-hub/messages/referencedResources';
import {describe, expect, it, vi} from 'vitest';

describe('referencedResources', () => {
    it('keeps only well-formed resources', () => {
        expect(
            toReferencedResources([
                {id: 'wf-1', kind: 'workflow', name: 'Lead Scoring'},
                {id: 'wf-2', kind: 'workflow'},
                null,
                'wf-3',
            ])
        ).toEqual([{id: 'wf-1', kind: 'workflow', name: 'Lead Scoring'}]);
        expect(toReferencedResources(undefined)).toEqual([]);
    });

    it('parses a JSON array and tolerates a missing or broken value', () => {
        const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

        expect(parseReferencedResourcesJson('[{"id":"wf-1","kind":"workflow","name":"Lead Scoring"}]')).toEqual([
            {id: 'wf-1', kind: 'workflow', name: 'Lead Scoring'},
        ]);
        expect(parseReferencedResourcesJson(null)).toEqual([]);
        expect(parseReferencedResourcesJson('{not json')).toEqual([]);

        warnSpy.mockRestore();
    });
});

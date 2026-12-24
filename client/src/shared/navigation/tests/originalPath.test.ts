import {toOriginalPath} from '@/shared/navigation/originalPath';
import {describe, expect, it} from 'vitest';

describe('toOriginalPath', () => {
    it.each([
        ['/automation/projects2', '/automation/projects'],
        ['/automation/project-deployments2', '/automation/deployments'],
        ['/automation/api-platform/api-collections2', '/automation/api-platform/api-collections'],
        ['/embedded/integrations2', '/embedded/integrations'],
        ['/settings/ai/skills2', '/settings/ai/skills'],
    ])('maps %s to %s', (redesignedPath, originalPath) => {
        expect(toOriginalPath(redesignedPath)).toBe(originalPath);
    });

    it('keeps the nested part of a redesigned path', () => {
        expect(toOriginalPath('/automation/knowledge-bases2/42')).toBe('/automation/knowledge-bases/42');
        expect(toOriginalPath('/settings/ai/skills2/new')).toBe('/settings/ai/skills/new');
    });

    it('keeps a path that has no redesigned page', () => {
        expect(toOriginalPath('/automation/projects')).toBe('/automation/projects');
        expect(toOriginalPath('/automation/projects/1/project-workflows/2')).toBe(
            '/automation/projects/1/project-workflows/2'
        );
    });
});

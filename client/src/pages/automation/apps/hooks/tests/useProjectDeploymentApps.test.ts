import {AppDeploymentStatus, ProjectDeploymentAppsQuery} from '@/shared/middleware/graphql';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {projectDeploymentAppsRefetchInterval} from '../useProjectDeploymentApps';

const NOW = new Date('2026-12-25T12:00:00Z');

const createRelease = (id: string, status: AppDeploymentStatus, finishedDate?: string) => ({finishedDate, id, status});

const getRefetchInterval = (deployments: ReturnType<typeof createRelease>[], currentDeploymentId?: string) =>
    projectDeploymentAppsRefetchInterval({
        state: {
            data: {
                projectDeploymentApps: [
                    {currentDeployment: currentDeploymentId ? {id: currentDeploymentId} : null, deployments},
                ],
            } as unknown as ProjectDeploymentAppsQuery,
        },
    });

describe('projectDeploymentAppsRefetchInterval', () => {
    beforeEach(() => {
        vi.useFakeTimers();

        vi.setSystemTime(NOW);
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('polls while a release is queued or building', () => {
        expect(getRefetchInterval([createRelease('1', AppDeploymentStatus.Queued)])).toBe(5000);
        expect(getRefetchInterval([createRelease('1', AppDeploymentStatus.Building)])).toBe(5000);
    });

    it('polls on when a release has just finished but is not the current one yet', () => {
        const release = createRelease('2', AppDeploymentStatus.Ready, '2026-12-25T11:59:30Z');

        expect(getRefetchInterval([release])).toBe(5000);
        expect(getRefetchInterval([release], '1')).toBe(5000);
    });

    it('stops when the finished release is the current one, finished long ago or failed', () => {
        expect(getRefetchInterval([createRelease('2', AppDeploymentStatus.Ready, '2026-12-25T11:59:30Z')], '2')).toBe(
            false
        );
        expect(getRefetchInterval([createRelease('2', AppDeploymentStatus.Ready, '2026-12-25T11:58:00Z')], '1')).toBe(
            false
        );
        expect(getRefetchInterval([createRelease('2', AppDeploymentStatus.Failed, '2026-12-25T11:59:30Z')], '1')).toBe(
            false
        );
        expect(getRefetchInterval([])).toBe(false);
    });
});

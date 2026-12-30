import {QueryClient} from '@tanstack/react-query';
import {describe, expect, it} from 'vitest';

import resetAppQueries from '../resetAppQueries';

describe('resetAppQueries', () => {
    it('drops the cached drafts and marks every app list stale', () => {
        const queryClient = new QueryClient();

        const draftQueryKeys = [
            ['app', {id: '5'}],
            ['appDraft', {appId: '5'}],
            ['byteChefAppPublishSource', {appId: '5'}],
            ['byteChefAppSourceDiff', {appId: '5'}],
        ];
        const listQueryKeys = [
            ['appAgents', {appId: '5'}],
            ['appBindableAgents', {appInstanceId: '13'}],
            ['appInstanceAgents', {appInstanceId: '13'}],
            ['appPreview', {appId: '5'}],
            ['apps', {workspaceId: '7'}],
            ['appsLeavingDraftCount', {projectId: '3', projectVersion: 1}],
            ['appVersions', {appId: '5'}],
            ['byteChefAppBuilderState', {appId: '5'}],
            ['byteChefApps', {workspaceId: '7'}],
            ['projectAppPublishReview', {projectId: '3'}],
            ['projectApps', {projectId: '3'}],
            ['workspaceApps', {workspaceId: '7'}],
        ];

        for (const queryKey of [...draftQueryKeys, ...listQueryKeys]) {
            queryClient.setQueryData(queryKey, {cached: true});
        }

        resetAppQueries(queryClient);

        for (const queryKey of draftQueryKeys) {
            expect(queryClient.getQueryData(queryKey)).toBeUndefined();
        }

        for (const queryKey of listQueryKeys) {
            expect(queryClient.getQueryState(queryKey)?.isInvalidated).toBe(true);
        }
    });
});

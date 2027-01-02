import {toToolApproval} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {stubGraphQl} from '@/shared/util/graphql-test-utils';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import AiHubToolApprovalCard from '../AiHubToolApprovalCard';
import ByteChefAppChangeApprovalBody from '../ByteChefAppChangeApprovalBody';
import {CreateByteChefAppApprovalBody, UpdateByteChefAppPlanApprovalBody} from '../ByteChefAppPlanApprovalBody';
import ProjectWithAppsPublishApprovalBody from '../ProjectWithAppsPublishApprovalBody';
import {TOOL_APPROVAL_BODIES} from '../toolApprovalBodies';

vi.mock('@/shared/middleware/graphqlFetcher', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphqlFetcher')),
    fetcher: (await import('@/shared/util/graphql-test-utils')).stubbedFetcher,
}));

describe('TOOL_APPROVAL_BODIES', () => {
    it('has a body for each of the four tools', () => {
        expect(TOOL_APPROVAL_BODIES).toEqual({
            createByteChefApp: CreateByteChefAppApprovalBody,
            publishProjectWithApps: ProjectWithAppsPublishApprovalBody,
            requestByteChefAppChange: ByteChefAppChangeApprovalBody,
            updateByteChefAppPlan: UpdateByteChefAppPlanApprovalBody,
        });
    });

    it('unblocks Allow of the card once the real body has checked the plan', async () => {
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        let answerReview: (value: unknown) => void = () => {};

        stubGraphQl({
            MyWorkspaceScopes: () => ({myWorkspaceScopes: ['APP_MANAGE']}),
            byteChefAppPlanReview: () => new Promise((resolve) => (answerReview = resolve)),
        });

        const respondToApproval = vi.fn().mockResolvedValue(undefined);

        render(
            <AiHubToolApprovalCard
                approval={toToolApproval(1234, undefined)}
                args={{plan: {name: 'Requests', screens: [], tables: [], workflows: []}}}
                artifact={{kind: 'tool-approval'}}
                respondToApproval={respondToApproval}
                toolName="createByteChefApp"
            />
        );

        const allowButton = screen.getByRole('button', {name: 'Allow'});

        await waitFor(() => expect(allowButton).toHaveAccessibleDescription('Checking the plan.'));

        expect(allowButton).toBeDisabled();

        answerReview({
            byteChefAppPlanReview: {
                builtWorkflowKeys: [],
                changes: [],
                fileColumnNames: {},
                links: [],
                planDeploymentOpen: false,
                planPublishOpen: false,
                problems: [],
                projectName: null,
                tableNames: {},
                triggeredWorkflowNames: {},
                workflowNames: {},
            },
        });

        await waitFor(() => expect(allowButton).toBeEnabled());

        await userEvent.click(allowButton);

        expect(respondToApproval).toHaveBeenCalledWith({approved: true, reason: undefined});
    });

    it('lets the person deny the change of an app that cannot be read', async () => {
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        stubGraphQl({MyWorkspaceScopes: () => ({myWorkspaceScopes: ['APP_MANAGE']})});

        const respondToApproval = vi.fn().mockResolvedValue(undefined);

        render(
            <AiHubToolApprovalCard
                approval={toToolApproval(1234, undefined)}
                args={{appId: 5, request: 'Add a form'}}
                artifact={{kind: 'tool-approval'}}
                respondToApproval={respondToApproval}
                toolName="requestByteChefAppChange"
            />
        );

        const allowButton = screen.getByRole('button', {name: 'Allow'});

        await waitFor(() =>
            expect(allowButton).toHaveAccessibleDescription(
                'The app could not be read, so its change cannot be allowed.'
            )
        );

        expect(allowButton).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Deny'}));

        expect(respondToApproval).toHaveBeenCalledWith({approved: false, reason: undefined});
    });
});

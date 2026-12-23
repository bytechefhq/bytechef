import {type ComponentType} from 'react';

import ByteChefAppChangeApprovalBody from './ByteChefAppChangeApprovalBody';
import {CreateByteChefAppApprovalBody, UpdateByteChefAppPlanApprovalBody} from './ByteChefAppPlanApprovalBody';
import ProjectWithAppsPublishApprovalBody from './ProjectWithAppsPublishApprovalBody';

export interface ToolApprovalBodyProps {
    args: Record<string, unknown>;
    blockedReasonId: string;
    onBlockedChange: (blocked: boolean) => void;
    resolved: boolean;
}

export const TOOL_APPROVAL_BODIES: Record<string, ComponentType<ToolApprovalBodyProps>> = {
    createByteChefApp: CreateByteChefAppApprovalBody,
    publishProjectWithApps: ProjectWithAppsPublishApprovalBody,
    requestByteChefAppChange: ByteChefAppChangeApprovalBody,
    updateByteChefAppPlan: UpdateByteChefAppPlanApprovalBody,
};

import {type ComponentType} from 'react';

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
    updateByteChefAppPlan: UpdateByteChefAppPlanApprovalBody,
};

import useAppManagePermission from '@/pages/automation/apps/hooks/useAppManagePermission';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useByteChefAppBuilderStateQuery} from '@/shared/middleware/graphql';
import {useGetProjectQuery} from '@/shared/queries/automation/projects.queries';
import {useEffect} from 'react';

import {ToolApprovalFieldList} from './ByteChefAppPlanDetails';
import ToolApprovalBlockedReason, {
    CHECKING_PERMISSIONS,
    MISSING_PERMISSION,
    type ToolApprovalBlockI,
} from './ToolApprovalBlockedReason';
import ToolApprovalUnreadableArguments from './ToolApprovalUnreadableArguments';
import {getOpenPlanStepsSentence, toContextField} from './byteChefAppPlanDescription';
import {type AppChangeArgumentsType, parseAppChangeArguments} from './toolApprovalArguments';
import {type ToolApprovalBodyProps} from './toolApprovalBodies';

const ALLOWS_SENTENCE =
    "Allowing this lets the assistant change this app's screen and connect its planned workflows in this chat without asking again. People who have the Development preview open see changes at once. The published screen of the app stays as it is.";

const CHECKING_APP: ToolApprovalBlockI = {pending: true, reason: 'Checking the app.'};

interface AppChangeProps {
    appName?: string;
    changeArguments: AppChangeArgumentsType;
    projectText?: string;
}

const AppChange = ({appName, changeArguments, projectText}: AppChangeProps) => {
    const {appId, request} = changeArguments;

    return (
        <ToolApprovalFieldList
            fields={[
                toContextField('App', appName === undefined ? `App ${appId}` : `${appName} (app ${appId})`),
                ...(projectText ? [toContextField('Project', projectText)] : []),
                toContextField('In the words of the assistant', request),
            ]}
        />
    );
};

interface PendingAppChangeProps extends Omit<ToolApprovalBodyProps, 'args' | 'resolved'> {
    changeArguments: AppChangeArgumentsType;
}

const PendingAppChange = ({blockedReasonId, changeArguments, onBlockedChange}: PendingAppChangeProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {canManage, permissionFailed, permissionPending, retryPermission} =
        useAppManagePermission(currentWorkspaceId);

    const builderStateQuery = useByteChefAppBuilderStateQuery({appId: changeArguments.appId}, {enabled: canManage});

    const builderState = builderStateQuery.data?.byteChefAppBuilderState;

    const projectQuery = useGetProjectQuery(
        Number(builderState?.projectId),
        undefined,
        canManage && builderState !== undefined
    );

    const project = projectQuery.data;

    const failedQueries = [builderStateQuery, projectQuery].filter((query) => query.isError);

    const getBlock = (): ToolApprovalBlockI | undefined => {
        if (permissionFailed) {
            return {reason: 'Your permissions could not be checked.', retry: retryPermission};
        }

        if (permissionPending) {
            return CHECKING_PERMISSIONS;
        }

        if (!canManage) {
            return MISSING_PERMISSION;
        }

        if (failedQueries.length > 0) {
            return {
                reason: 'The app could not be read, so its change cannot be allowed.',
                retry: () => failedQueries.forEach((query) => void query.refetch()),
            };
        }

        if (!builderState || !project || builderStateQuery.isFetching || projectQuery.isFetching) {
            return CHECKING_APP;
        }

        return undefined;
    };

    const block = getBlock();
    const blocked = block !== undefined;
    const openPlanStepsSentence = builderState && getOpenPlanStepsSentence(builderState);

    useEffect(() => onBlockedChange(blocked), [blocked, onBlockedChange]);

    return (
        <>
            <AppChange
                appName={builderState?.name}
                changeArguments={changeArguments}
                projectText={project && `${project.name} (project ${project.id})`}
            />

            <p className="text-sm">{ALLOWS_SENTENCE}</p>

            {openPlanStepsSentence && <p className="text-sm">{openPlanStepsSentence}</p>}

            {block && <ToolApprovalBlockedReason block={block} id={blockedReasonId} />}
        </>
    );
};

const ByteChefAppChangeApprovalBody = (props: ToolApprovalBodyProps) => {
    const {args, resolved, ...pendingProps} = props;

    const changeArguments = parseAppChangeArguments(args);

    if (!changeArguments) {
        return <ToolApprovalUnreadableArguments {...props} />;
    }

    return resolved ? (
        <AppChange changeArguments={changeArguments} />
    ) : (
        <PendingAppChange {...pendingProps} changeArguments={changeArguments} />
    );
};

export default ByteChefAppChangeApprovalBody;

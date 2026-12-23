import {toVisibleName} from '@/pages/automation/apps/byteChefAppSourceText';
import {SOURCE_NOT_SHOWN} from '@/pages/automation/apps/components/ByteChefAppSourceDifference';
import ProjectAppPublishReview from '@/pages/automation/apps/components/ProjectAppPublishReview';
import useAppManagePermission from '@/pages/automation/apps/hooks/useAppManagePermission';
import useByteChefAppPublishSources from '@/pages/automation/apps/hooks/useByteChefAppPublishSources';
import useShownPublishSources from '@/pages/automation/apps/hooks/useShownPublishSources';
import useShownRevisionChanges, {formatChangeCount} from '@/pages/automation/apps/hooks/useShownRevisionChanges';
import ProjectWorkflowVersionChangeDialog from '@/pages/automation/project/components/ProjectWorkflowVersionChangeDialog';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import VersionWorkflowChangesList from '@/shared/components/version-workflow-changes/VersionWorkflowChangesList';
import {
    AppPublishReviewState,
    useMyWorkspaceScopesQuery,
    useProjectAppPublishReviewQuery,
    useProjectVersionWorkflowChangesQuery,
} from '@/shared/middleware/graphql';
import {useGetProjectQuery} from '@/shared/queries/automation/projects.queries';
import {useEffect, useMemo, useState} from 'react';

import {ToolApprovalFieldList} from './ByteChefAppPlanDetails';
import ToolApprovalBlockedReason, {
    CHECKING_PERMISSIONS,
    MISSING_PERMISSION,
    type ToolApprovalBlockI,
} from './ToolApprovalBlockedReason';
import ToolApprovalUnreadableArguments from './ToolApprovalUnreadableArguments';
import {type PlanFieldI} from './byteChefAppPlanDescription';
import {type PublishArgumentsType, parsePublishArguments} from './toolApprovalArguments';
import {type ToolApprovalBodyProps} from './toolApprovalBodies';

const CHANGED_AFTER_CARD: ToolApprovalBlockI = {
    reason: 'The project changed after this card was made. Ask the assistant to publish again.',
};

const PUBLISHES_CURRENT_WORKFLOWS =
    'Allowing this publishes the workflows as they are at that moment, also changes made after this list was loaded.';

const CHECKING_PROJECT: ToolApprovalBlockI = {pending: true, reason: 'Checking the project.'};

const REQUIRED_RIGHTS = [
    {right: 'to view workflows', scope: 'WORKFLOW_VIEW'},
    {right: 'to edit workflows', scope: 'WORKFLOW_EDIT'},
    {right: 'to publish projects', scope: 'PROJECT_PUBLISH'},
];

const RIGHTS_FORMAT = new Intl.ListFormat('en');

const hasSameKeys = (firstKeys: string[], secondKeys: string[]) => {
    const firstKeySet = new Set(firstKeys);
    const secondKeySet = new Set(secondKeys);

    return firstKeySet.size === secondKeySet.size && [...firstKeySet].every((key) => secondKeySet.has(key));
};

const toField = (label: string, texts: string[], emptyText?: string): PlanFieldI => ({
    compared: false,
    emptyText,
    items: texts.map((text) => ({id: text, text})),
    label,
});

const describeCall = (
    {description, projectId}: PublishArgumentsType,
    project = `Project ${projectId}`
): PlanFieldI[] => [
    toField('Project', [project]),
    toField('Version description', description == null ? [] : [description], 'None'),
];

const ResolvedPublish = ({publishArguments}: {publishArguments: PublishArgumentsType}) => (
    <ToolApprovalFieldList
        fields={[
            ...describeCall(publishArguments),
            toField('Unread sources', publishArguments.unreadKeys, 'None'),
            toField('Other app reviews', publishArguments.contentKeys, 'None'),
        ]}
    />
);

interface PendingPublishProps extends Omit<ToolApprovalBodyProps, 'args' | 'resolved'> {
    publishArguments: PublishArgumentsType;
}

const PendingPublish = ({blockedReasonId, onBlockedChange, publishArguments}: PendingPublishProps) => {
    const [selectedWorkflowUuid, setSelectedWorkflowUuid] = useState<string | undefined>();

    const {contentKeys, projectId, unreadKeys} = publishArguments;

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const permission = useAppManagePermission(currentWorkspaceId);

    const {canManage} = permission;

    const {
        data: projectScopesData,
        isError: projectScopesFailed,
        refetch: refetchProjectScopes,
    } = useMyWorkspaceScopesQuery({workspaceId: String(currentWorkspaceId)}, {enabled: canManage});

    const missingRights = REQUIRED_RIGHTS.filter(
        ({scope}) => projectScopesData && !projectScopesData.myWorkspaceScopes.includes(scope)
    ).map(({right, scope}) => `${right} (${scope})`);

    const canPublish = canManage && projectScopesData !== undefined && missingRights.length === 0;

    const projectQuery = useGetProjectQuery(Number(projectId), undefined, canPublish);

    const project = projectQuery.data;
    const projectVersion = project?.lastProjectVersion;

    const workflowChangesQuery = useProjectVersionWorkflowChangesQuery(
        {projectId, projectVersion: projectVersion ?? 0},
        {enabled: canPublish && projectVersion != null}
    );

    const workflowChanges = workflowChangesQuery.data?.projectVersionWorkflowChanges;

    const reviewQuery = useProjectAppPublishReviewQuery({projectId}, {enabled: canPublish});

    const reviews = reviewQuery.data?.projectAppPublishReview;

    const unreadReviews = (reviews ?? []).filter((review) => review.state === AppPublishReviewState.SourceUnread);

    const sourceStates = useByteChefAppPublishSources(
        unreadReviews.map((review) => review.appId),
        canPublish
    );

    const {failedAppIds, onOpenChange, onShowFailed, onShown, openAppId, shownAppIds} =
        useShownPublishSources(sourceStates);

    const {changeCount: workflowListChangeCount} = useShownRevisionChanges(
        workflowChanges && JSON.stringify(workflowChanges)
    );

    const visibleWorkflowChanges = useMemo(
        () =>
            workflowChanges && {
                ...workflowChanges,
                workflows: workflowChanges.workflows.map((workflow) => ({
                    ...workflow,
                    label: workflow.label && toVisibleName(workflow.label),
                })),
            },
        [workflowChanges]
    );

    const failedQueries = [projectQuery, workflowChangesQuery, reviewQuery].filter((query) => query.isError);
    const failedSourceStates = [...sourceStates.values()].filter((sourceState) => sourceState.failed);

    const getBlock = (): ToolApprovalBlockI | undefined => {
        if (permission.permissionFailed) {
            return {reason: 'Your permissions could not be checked.', retry: permission.retryPermission};
        }

        if (permission.permissionPending) {
            return CHECKING_PERMISSIONS;
        }

        if (!canManage) {
            return MISSING_PERMISSION;
        }

        if (!projectScopesData) {
            return projectScopesFailed
                ? {reason: 'Your permissions could not be checked.', retry: () => void refetchProjectScopes()}
                : CHECKING_PERMISSIONS;
        }

        if (missingRights.length > 0) {
            return {reason: `You do not have the right ${RIGHTS_FORMAT.format(missingRights)}.`};
        }

        if (failedQueries.length > 0 || failedSourceStates.length > 0) {
            return {
                reason: 'The project could not be checked.',
                retry: () => {
                    failedQueries.forEach((query) => void query.refetch());
                    failedSourceStates.forEach((sourceState) => sourceState.retry());
                },
            };
        }

        if (!reviews) {
            return CHECKING_PROJECT;
        }

        const currentUnreadKeys = unreadReviews.map((review) => review.contentKey ?? '');

        const currentContentKeys = reviews.flatMap((review) =>
            review.contentKey && review.state !== AppPublishReviewState.SourceUnread ? [review.contentKey] : []
        );

        const sourceReplaced = unreadReviews.some((review) => {
            const publishSource = sourceStates.get(review.appId)?.publishSource;

            return publishSource && publishSource.contentKey !== review.contentKey;
        });

        if (
            sourceReplaced ||
            !hasSameKeys(unreadKeys, currentUnreadKeys) ||
            !hasSameKeys(contentKeys, currentContentKeys)
        ) {
            return CHANGED_AFTER_CARD;
        }

        if (
            !project ||
            !workflowChanges ||
            projectQuery.isFetching ||
            workflowChangesQuery.isFetching ||
            unreadReviews.some(({appId}) => !sourceStates.get(appId)?.publishSource)
        ) {
            return CHECKING_PROJECT;
        }

        if (unreadReviews.some(({appId}) => failedAppIds.includes(appId))) {
            return {reason: SOURCE_NOT_SHOWN};
        }

        const notShownReviews = unreadReviews.filter(({appId}) => !shownAppIds.includes(appId));

        if (notShownReviews.some(({appId}) => appId === openAppId)) {
            return {pending: true, reason: 'Loading the source.'};
        }

        return notShownReviews.length > 0
            ? {reason: `Still to be opened: ${notShownReviews.map(({name}) => toVisibleName(name)).join(', ')}.`}
            : undefined;
    };

    const block = getBlock();
    const blocked = block !== undefined;

    useEffect(() => onBlockedChange(blocked), [blocked, onBlockedChange]);

    return (
        <>
            <ToolApprovalFieldList
                fields={describeCall(publishArguments, project && `${project.name} (project ${projectId})`)}
            />

            {canPublish && (
                <section aria-label="Workflows" className="space-y-2">
                    <h4 className="text-sm font-medium">Workflows</h4>

                    <VersionWorkflowChangesList
                        changes={visibleWorkflowChanges}
                        isError={workflowChangesQuery.isError}
                        isLoading={workflowChangesQuery.isLoading}
                        onWorkflowClick={setSelectedWorkflowUuid}
                    />

                    <p className="text-sm text-content-warning-primary" role="status">
                        {workflowListChangeCount > 0 &&
                            `The list of workflows changed while it was shown${formatChangeCount(workflowListChangeCount)}. Check it again.`}
                    </p>

                    <p className="text-sm">{PUBLISHES_CURRENT_WORKFLOWS}</p>

                    <p className="text-sm">The version also includes the agents and data syncs of the project.</p>
                </section>
            )}

            <ProjectAppPublishReview
                reviewFailed={reviewQuery.isError}
                reviews={reviews ?? []}
                unreadSources={{
                    ...permission,
                    failedAppIds,
                    onOpenChange,
                    onShowFailed,
                    onShown,
                    openAppId,
                    shownAppIds,
                    sourceStates,
                    workspaceId: String(currentWorkspaceId),
                }}
            />

            {unreadReviews.length > 0 && (
                <p className="text-sm font-medium">
                    Allowing this confirms that you have read every source shown here.
                </p>
            )}

            {block && <ToolApprovalBlockedReason block={block} id={blockedReasonId} />}

            {selectedWorkflowUuid && projectVersion != null && (
                <ProjectWorkflowVersionChangeDialog
                    draft
                    onClose={() => setSelectedWorkflowUuid(undefined)}
                    projectId={Number(projectId)}
                    projectVersion={projectVersion}
                    workflowUuid={selectedWorkflowUuid}
                />
            )}
        </>
    );
};

const ProjectWithAppsPublishApprovalBody = (props: ToolApprovalBodyProps) => {
    const {args, resolved, ...pendingProps} = props;

    const publishArguments = parsePublishArguments(args);

    if (!publishArguments) {
        return <ToolApprovalUnreadableArguments {...props} />;
    }

    return resolved ? (
        <ResolvedPublish publishArguments={publishArguments} />
    ) : (
        <PendingPublish {...pendingProps} publishArguments={publishArguments} />
    );
};

export default ProjectWithAppsPublishApprovalBody;

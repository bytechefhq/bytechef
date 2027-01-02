import useAppManagePermission from '@/pages/automation/apps/hooks/useAppManagePermission';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    AppAgentState,
    ByteChefAppBuilderStateQuery,
    ByteChefAppPlanNamesQuery,
    ByteChefAppPlanReviewQuery,
    ColumnType,
    useByteChefAppBuilderStateQuery,
    useByteChefAppPlanNamesQuery,
    useByteChefAppPlanReviewQuery,
} from '@/shared/middleware/graphql';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {useEffect} from 'react';

import ByteChefAppPlanDetails from './ByteChefAppPlanDetails';
import ToolApprovalBlockedReason, {
    CHECKING_PERMISSIONS,
    MISSING_PERMISSION,
    type ToolApprovalBlockI,
} from './ToolApprovalBlockedReason';
import ToolApprovalUnreadableArguments from './ToolApprovalUnreadableArguments';
import {
    comparePlans,
    describePlan,
    getOpenPlanStepsSentence,
    isPlannedWorkflow,
    toContextField,
} from './byteChefAppPlanDescription';
import {
    type ByteChefAppPlanArgumentsI,
    type ByteChefAppPlanType,
    parseCreateArguments,
    parsePlan,
    parseUpdateArguments,
} from './toolApprovalArguments';
import {type ToolApprovalBodyProps} from './toolApprovalBodies';

type BuilderStateType = ByteChefAppBuilderStateQuery['byteChefAppBuilderState'];

type PlanNamesType = ByteChefAppPlanNamesQuery['byteChefAppPlanNames'];

type PlanReviewType = ByteChefAppPlanReviewQuery['byteChefAppPlanReview'];

const DEPLOYS_SENTENCE =
    'Allowing this also publishes the project and deploys it in Development once. If a workflow still needs a connection or a value, the deployment asks again.';

const CHANGE_ALLOWED_SENTENCE = "Allowing this also lets the assistant change the app's screen in this chat.";

const CHANGED_AFTER_CARD: ToolApprovalBlockI = {
    reason: 'The app was changed after this card was made. Ask the assistant to change the plan again.',
};

const CHECKING_PLAN: ToolApprovalBlockI = {pending: true, reason: 'Checking the plan.'};

const CHECKING_PLAN_AGAIN: ToolApprovalBlockI = {pending: true, reason: 'Checking the plan again.'};

const TOOLS_NOT_KEPT_SENTENCE = 'What the agents could do at the time of the decision is not kept here.';

const isUnread = ({abilities}: PlanReviewType['agents'][number]) =>
    abilities.state === AppAgentState.Unavailable || abilities.state === AppAgentState.Unreadable;

const describeProject = (
    {appId, plan}: ByteChefAppPlanArgumentsI,
    builderState?: BuilderStateType,
    planNames?: PlanNamesType,
    planReview?: PlanReviewType
) => {
    const projectId = plan.projectId ?? builderState?.projectId ?? planNames?.projectId;

    if (projectId == null) {
        return appId ? undefined : 'New project with the name of the app';
    }

    const projectName = planReview?.projectName ?? planNames?.projectName;

    return projectName ? `${projectName} (project ${projectId})` : `Project ${projectId}`;
};

const toBeforeDescription = (currentPlan: ByteChefAppPlanType, builderState: BuilderStateType) =>
    describePlan(currentPlan, {
        agents: builderState.neededAgents,
        fileColumnNames: Object.fromEntries(
            builderState.tables.map(({columns, key}) => [
                key,
                columns.filter(({type}) => type === ColumnType.File).map(({name}) => name),
            ])
        ),
        links: builderState.tables.flatMap(({key, links}) =>
            links.map(({column, columns, labelColumn, tableName}) => ({
                column,
                columns: columns.map(({name}) => name),
                key,
                labelColumn,
                tableName,
            }))
        ),
        tableNames: Object.fromEntries(builderState.tables.map(({key, tableName}) => [key, tableName])),
        workflowNames: Object.fromEntries(
            builderState.workflows.flatMap(({key, name}) => (name == null ? [] : [[key, name]]))
        ),
    });

interface PlanViewProps {
    agentsCurrent?: boolean;
    builderState?: BuilderStateType;
    currentPlan?: ByteChefAppPlanType;
    planArguments: ByteChefAppPlanArgumentsI;
    planNames?: PlanNamesType;
    planReview?: PlanReviewType;
    planReviewCurrent?: boolean;
    planReviewFailed?: boolean;
}

const PlanView = ({
    agentsCurrent = false,
    builderState,
    currentPlan,
    planArguments,
    planNames,
    planReview,
    planReviewCurrent = false,
    planReviewFailed = false,
}: PlanViewProps) => {
    const {appId, plan} = planArguments;

    const builtWorkflowUuids = Object.fromEntries(
        (currentPlan?.workflows ?? []).flatMap(({key, workflowUuid}) =>
            workflowUuid == null ? [] : [[key, workflowUuid]]
        )
    );

    const description = describePlan(plan, {
        ...planReview,
        ...planNames,
        abilitiesFailed: planReviewFailed,
        abilitiesShown: agentsCurrent,
        agents: planNames?.agents ?? (agentsCurrent ? planReview?.agents : undefined),
        builtWorkflowUuids,
        fileColumnNames: planReviewCurrent ? planReview?.fileColumnNames : undefined,
        links: planReviewCurrent ? planReview?.links : undefined,
    });

    const project = describeProject(planArguments, builderState, planNames, planReview);
    const appName = builderState?.name ?? planNames?.appName;

    const contextFields = [
        ...(appId ? [toContextField('App', appName ? `${appName} (app ${appId})` : `App ${appId}`)] : []),
        ...(project ? [toContextField('Project', project)] : []),
    ];

    const buildsWorkflow = plan.workflows.some(isPlannedWorkflow);
    const openPlanStepsSentence = appId && planReview && getOpenPlanStepsSentence(planReview);

    return (
        <>
            {planReview && planReview.changes.length > 0 && (
                <section className="space-y-1 rounded-md border border-stroke-warning-secondary p-2 text-sm">
                    <h4 className="font-semibold">What this change opens up or takes away</h4>

                    <ul aria-label="What this change opens up or takes away" className="list-disc space-y-1 pl-4">
                        {planReview.changes.map((change, index) => (
                            <li className="break-words" key={index}>
                                {toVisibleName(change)}
                            </li>
                        ))}
                    </ul>
                </section>
            )}

            <ByteChefAppPlanDetails
                contextFields={contextFields}
                plan={
                    builderState && currentPlan
                        ? comparePlans(toBeforeDescription(currentPlan, builderState), description)
                        : description
                }
            />

            <p className="text-sm">Everyone who can open the app can use these operations with any input.</p>

            {appId && <p className="text-sm">{CHANGE_ALLOWED_SENTENCE}</p>}

            {buildsWorkflow && !appId && plan.projectId == null && <p className="text-sm">{DEPLOYS_SENTENCE}</p>}

            {openPlanStepsSentence && <p className="text-sm">{openPlanStepsSentence}</p>}
        </>
    );
};

interface PendingPlanProps extends Omit<ToolApprovalBodyProps, 'resolved'> {
    planArguments: ByteChefAppPlanArgumentsI;
}

const PendingPlan = ({args, blockedReasonId, onBlockedChange, planArguments}: PendingPlanProps) => {
    const {appId, expectedPlanSha256} = planArguments;

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {canManage, permissionFailed, permissionPending, retryPermission} =
        useAppManagePermission(currentWorkspaceId);

    const {
        data: planReviewData,
        isError: planReviewFailed,
        isFetching: planReviewFetching,
        refetch: refetchPlanReview,
    } = useByteChefAppPlanReviewQuery(
        {
            plan: args.plan,
            workspaceId: String(currentWorkspaceId),
            ...(appId ? {appId, expectedPlanSha256} : {}),
        },
        {enabled: canManage}
    );

    const {
        data: builderStateData,
        isError: builderStateFailed,
        isFetching: builderStateFetching,
        refetch: refetchBuilderState,
    } = useByteChefAppBuilderStateQuery({appId: appId ?? ''}, {enabled: canManage && appId !== undefined});

    const planReview = planReviewData?.byteChefAppPlanReview;
    const builderState = builderStateData?.byteChefAppBuilderState;
    const planReplaced = builderState !== undefined && builderState.planSha256 !== expectedPlanSha256;
    const currentPlan = builderState && !planReplaced ? parsePlan(builderState.plan) : undefined;
    const problems = planReview?.problems ?? [];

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

        if (planReviewFailed || builderStateFailed) {
            return {
                reason: 'The plan could not be checked.',
                retry: () => {
                    if (planReviewFailed) {
                        void refetchPlanReview();
                    }

                    if (builderStateFailed) {
                        void refetchBuilderState();
                    }
                },
            };
        }

        if (planReviewFetching || builderStateFetching) {
            return planReview && (!appId || builderState) ? CHECKING_PLAN_AGAIN : CHECKING_PLAN;
        }

        if (planReplaced) {
            return CHANGED_AFTER_CARD;
        }

        if (!planReview || (appId && !builderState)) {
            return CHECKING_PLAN;
        }

        if (problems.length > 0) {
            return {
                reason: 'The plan has problems. Ask the assistant to solve them.',
                ...(planReview.agents.some(isUnread) ? {retry: () => void refetchPlanReview()} : {}),
            };
        }

        if (appId && !currentPlan) {
            return {reason: 'The current plan of the app cannot be read, so the changes cannot be shown.'};
        }

        return undefined;
    };

    const block = getBlock();
    const blocked = block !== undefined;

    useEffect(() => onBlockedChange(blocked), [blocked, onBlockedChange]);

    return (
        <>
            <PlanView
                agentsCurrent={!planReviewFailed && !planReplaced}
                builderState={builderState}
                currentPlan={currentPlan}
                planArguments={planArguments}
                planReview={planReview}
                planReviewCurrent={!planReviewFailed && !planReviewFetching && !planReplaced}
                planReviewFailed={planReviewFailed}
            />

            {problems.length > 0 && (
                <ul aria-label="Problems" className="list-disc space-y-1 pl-4 text-sm text-destructive">
                    {problems.map((problem, index) => (
                        <li className="break-words" key={index}>
                            {toVisibleName(problem)}
                        </li>
                    ))}
                </ul>
            )}

            {block && <ToolApprovalBlockedReason block={block} id={blockedReasonId} />}
        </>
    );
};

const ResolvedPlan = ({args, planArguments}: Pick<PendingPlanProps, 'args' | 'planArguments'>) => {
    const {appId, plan} = planArguments;

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {canManage} = useAppManagePermission(currentWorkspaceId);

    const {data: planNamesData} = useByteChefAppPlanNamesQuery(
        {plan: args.plan, workspaceId: String(currentWorkspaceId), ...(appId ? {appId} : {})},
        {enabled: canManage, staleTime: Infinity}
    );

    return (
        <>
            <PlanView planArguments={planArguments} planNames={planNamesData?.byteChefAppPlanNames} />

            {plan.agents.length > 0 && <p className="text-sm">{TOOLS_NOT_KEPT_SENTENCE}</p>}
        </>
    );
};

const renderPlan = (props: ToolApprovalBodyProps, planArguments: ByteChefAppPlanArgumentsI | undefined) => {
    const {resolved, ...pendingProps} = props;

    if (!planArguments) {
        return <ToolApprovalUnreadableArguments {...props} />;
    }

    return resolved ? (
        <ResolvedPlan args={props.args} planArguments={planArguments} />
    ) : (
        <PendingPlan {...pendingProps} planArguments={planArguments} />
    );
};

export const CreateByteChefAppApprovalBody = (props: ToolApprovalBodyProps) =>
    renderPlan(props, parseCreateArguments(props.args));

export const UpdateByteChefAppPlanApprovalBody = (props: ToolApprovalBodyProps) =>
    renderPlan(props, parseUpdateArguments(props.args));

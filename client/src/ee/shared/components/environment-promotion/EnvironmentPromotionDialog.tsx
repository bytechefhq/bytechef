import {Dialog, DialogContent, type DialogStepI, DialogWizard, useDialogSteps} from '@/components/Dialog';
import BetaBadge from '@/shared/components/BetaBadge';
import {ENVIRONMENT_CONFIGS} from '@/shared/constants/environmentConfigs';
import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import {PromotionResourceType} from '@/shared/middleware/graphql';
import {RocketIcon} from 'lucide-react';
import {ReactNode, useCallback, useEffect, useMemo, useState} from 'react';
import {toast} from 'sonner';

import EnvironmentPromotionChangesStep from './EnvironmentPromotionChangesStep';
import EnvironmentPromotionConfirmStep from './EnvironmentPromotionConfirmStep';
import EnvironmentPromotionConnectionsStep from './EnvironmentPromotionConnectionsStep';
import EnvironmentPromotionDialogFooter from './EnvironmentPromotionDialogFooter';
import EnvironmentPromotionTargetStep from './EnvironmentPromotionTargetStep';
import {useEnvironmentPromotionDialog} from './hooks/useEnvironmentPromotionDialog';

const WARNING_TOAST_DURATION = 15000;

const RESOURCE_TYPES_WITHOUT_ENABLED_STATE = new Set<PromotionResourceType>([
    PromotionResourceType.DataTable,
    PromotionResourceType.KnowledgeBase,
]);

export interface EnvironmentPromotionDialogProps {
    onClose: () => void;
    onPromoted?: (result: {created: boolean; targetEnvironmentId: number; targetId: string}) => void;
    resourceType: PromotionResourceType;
    sourceEnvironmentId: number;
    sourceId: string;
    sourceName: string;
    targetListPath: string;
    parameters?: Record<string, string>;
    targetStepExtension?: (props: {
        onParametersChange: (parameters: Record<string, string>) => void;
        targetEnvironmentId: string | undefined;
    }) => ReactNode;
}

interface EnvironmentPromotionStepContentProps {
    promotionDialog: ReturnType<typeof useEnvironmentPromotionDialog>;
    targetStepExtension?: ReactNode;
}

const EnvironmentPromotionStepContent = ({
    promotionDialog,
    targetStepExtension,
}: EnvironmentPromotionStepContentProps) => {
    const {completedStepIds, currentStep, goToNextStep, isPending} = useDialogSteps();

    const {
        completeReturnToReview,
        destructiveChangeCount,
        handleLinkTarget,
        handleTargetConnectionIdChange,
        handleTargetEnvironmentIdChange,
        isDestructiveAcknowledged,
        isLinkTargetPending,
        isPreviewError,
        isPreviewLoading,
        isPreviewStale,
        isReturnToReviewPending,
        mappings,
        preview,
        previewError,
        setDestructiveAcknowledged,
        targetEnvironmentId,
        targetEnvironmentLabel,
        targetEnvironmentOptions,
        unresolvedConnectionCount,
    } = promotionDialog;

    useEffect(() => {
        if (
            !isReturnToReviewPending ||
            isPending ||
            currentStep.id !== 'target' ||
            currentStep.canProceed === false ||
            completedStepIds.size > 0
        ) {
            return;
        }

        completeReturnToReview();

        goToNextStep().catch(() => undefined);
    }, [completeReturnToReview, completedStepIds, currentStep, goToNextStep, isPending, isReturnToReviewPending]);

    if (currentStep.id === 'target' || !preview) {
        return (
            <EnvironmentPromotionTargetStep
                isLinkTargetPending={isLinkTargetPending}
                isPreviewError={isPreviewError}
                isPreviewLoading={isPreviewLoading}
                onLinkTarget={handleLinkTarget}
                onTargetEnvironmentIdChange={handleTargetEnvironmentIdChange}
                preview={preview}
                previewError={previewError}
                targetEnvironmentId={targetEnvironmentId}
                targetEnvironmentLabel={targetEnvironmentLabel}
                targetEnvironmentOptions={targetEnvironmentOptions}
                targetStepExtension={targetStepExtension}
            />
        );
    }

    if (currentStep.id === 'changes') {
        return (
            <EnvironmentPromotionChangesStep
                isPreviewStale={isPreviewStale}
                preview={preview}
                targetLabel={targetEnvironmentLabel}
            />
        );
    }

    if (currentStep.id === 'connections') {
        return (
            <EnvironmentPromotionConnectionsStep
                mappings={mappings}
                onTargetConnectionIdChange={handleTargetConnectionIdChange}
                preview={preview}
                unresolvedConnectionCount={unresolvedConnectionCount}
            />
        );
    }

    return (
        <EnvironmentPromotionConfirmStep
            destructiveChangeCount={destructiveChangeCount}
            isDestructiveAcknowledged={isDestructiveAcknowledged}
            onDestructiveAcknowledgedChange={setDestructiveAcknowledged}
            preview={preview}
            targetLabel={targetEnvironmentLabel}
        />
    );
};

const EnvironmentPromotionDialog = ({
    onClose,
    onPromoted,
    parameters,
    resourceType,
    sourceEnvironmentId,
    sourceId,
    sourceName,
    targetListPath,
    targetStepExtension,
}: EnvironmentPromotionDialogProps) => {
    const [extensionParameters, setExtensionParameters] = useState<Record<string, string> | undefined>();
    const [open, setOpen] = useState(true);

    const mergedParameters = useMemo(
        () => ({...parameters, ...extensionParameters}),
        [extensionParameters, parameters]
    );

    const promotionDialog = useEnvironmentPromotionDialog({
        isParametersReady: !targetStepExtension || extensionParameters !== undefined,
        parameters: mergedParameters,
        resourceType,
        sourceEnvironmentId,
        sourceId,
    });

    const navigateInEnvironment = useNavigateInEnvironment();

    const {
        destructiveChangeCount,
        handlePromote,
        isDestructiveAcknowledged,
        isPreviewError,
        isPreviewFetching,
        isPromotePending,
        preview,
        targetEnvironmentId,
        wizardResetKey,
    } = promotionDialog;

    const hasConnections = (preview?.connections.length || 0) > 0;

    const steps = useMemo<DialogStepI[]>(
        () => [
            {canProceed: !!preview && !isPreviewError && !isPreviewFetching, id: 'target', label: 'Target'},
            {id: 'changes', label: 'Review changes'},
            ...(hasConnections ? [{id: 'connections', label: 'Connections'}] : []),
            {
                canProceed:
                    !isPromotePending &&
                    !isPreviewFetching &&
                    (destructiveChangeCount === 0 || isDestructiveAcknowledged),
                id: 'confirm',
                label: 'Confirm',
            },
        ],
        [
            destructiveChangeCount,
            hasConnections,
            isDestructiveAcknowledged,
            isPreviewError,
            isPreviewFetching,
            isPromotePending,
            preview,
        ]
    );

    const handleExtensionParametersChange = useCallback((nextParameters: Record<string, string>) => {
        setExtensionParameters((currentParameters) =>
            JSON.stringify(currentParameters) === JSON.stringify(nextParameters) ? currentParameters : nextParameters
        );
    }, []);

    const closeDialog = () => {
        setOpen(false);

        onClose();
    };

    const handlePromoteComplete = async () => {
        const result = await handlePromote();

        if (!result || targetEnvironmentId == null) {
            return;
        }

        const targetConfig = ENVIRONMENT_CONFIGS[targetEnvironmentId];
        const targetLabel = targetConfig ? targetConfig.label : `environment ${targetEnvironmentId}`;

        const createdDescription = RESOURCE_TYPES_WITHOUT_ENABLED_STATE.has(resourceType)
            ? `A new "${sourceName}" counterpart was created in ${targetLabel}.`
            : `A new "${sourceName}" counterpart was created disabled in ${targetLabel}; enable it after reviewing its connections.`;

        const descriptionLines = [
            result.created
                ? createdDescription
                : `The existing "${sourceName}" counterpart in ${targetLabel} was updated.`,
        ];

        if (result.created && result.targetUrl) {
            descriptionLines.push(`New URL: ${result.targetUrl}`);
        }

        if (result.unresolvedConnectionIds.length > 0) {
            descriptionLines.push(`${result.unresolvedConnectionIds.length} connections still need a binding.`);
        }

        const targetId = result.targetId;

        const hasWarnings = result.warnings.length > 0;

        const showToast = hasWarnings ? toast.warning : toast.success;

        showToast(hasWarnings ? `Promoted to ${targetLabel} with warnings` : `Promoted to ${targetLabel}`, {
            action: {
                label: `View in ${targetLabel}`,
                onClick: () => {
                    navigateInEnvironment(
                        targetEnvironmentId,
                        resourceType === PromotionResourceType.AppInstance
                            ? `${targetListPath}/${targetId}`
                            : targetListPath,
                        {
                            state:
                                resourceType === PromotionResourceType.ProjectDeployment
                                    ? {projectDeploymentId: +targetId}
                                    : undefined,
                        }
                    );
                },
            },
            description: [descriptionLines.join(' '), ...result.warnings].join('\n'),
            duration: hasWarnings ? WARNING_TOAST_DURATION : undefined,
        });

        onPromoted?.({created: result.created, targetEnvironmentId, targetId: result.targetId});

        closeDialog();
    };

    return (
        <Dialog
            onOpenChange={(nextOpen) => {
                if (!nextOpen) {
                    closeDialog();
                }
            }}
            open={open}
        >
            <DialogContent hasSidebar>
                <DialogWizard
                    footer={<EnvironmentPromotionDialogFooter isPromotePending={isPromotePending} />}
                    icon={<RocketIcon />}
                    onComplete={handlePromoteComplete}
                    resetKey={wizardResetKey}
                    steps={steps}
                    title={`Promote "${sourceName}"`}
                    titleBadge={<BetaBadge />}
                >
                    <EnvironmentPromotionStepContent
                        promotionDialog={promotionDialog}
                        targetStepExtension={targetStepExtension?.({
                            onParametersChange: handleExtensionParametersChange,
                            targetEnvironmentId: targetEnvironmentId?.toString(),
                        })}
                    />
                </DialogWizard>
            </DialogContent>
        </Dialog>
    );
};

export default EnvironmentPromotionDialog;

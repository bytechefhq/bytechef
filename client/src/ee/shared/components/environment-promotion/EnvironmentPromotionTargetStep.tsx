import Badge from '@/components/Badge/Badge';
import LoadingIcon from '@/components/LoadingIcon';
import {Alert, AlertDescription, AlertTitle} from '@/components/ui/alert';
import {Button} from '@/components/ui/button';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select';
import {AlertTriangleIcon, Link2Icon} from 'lucide-react';
import {ReactNode} from 'react';

import {EnvironmentOptionI, EnvironmentPromotionPreviewType} from './hooks/useEnvironmentPromotionDialog';

export interface EnvironmentPromotionTargetStepProps {
    isLinkTargetPending?: boolean;
    isPreviewError: boolean;
    isPreviewLoading: boolean;
    onLinkTarget?: (targetId: string) => Promise<void>;
    onTargetEnvironmentIdChange: (targetEnvironmentId: number) => void;
    preview: EnvironmentPromotionPreviewType | undefined;
    previewError: unknown;
    targetEnvironmentId: number | undefined;
    targetEnvironmentLabel?: string;
    targetEnvironmentOptions: EnvironmentOptionI[];
    targetStepExtension?: ReactNode;
}

const EnvironmentPromotionTargetStep = ({
    isLinkTargetPending = false,
    isPreviewError,
    isPreviewLoading,
    onLinkTarget,
    onTargetEnvironmentIdChange,
    preview,
    previewError,
    targetEnvironmentId,
    targetEnvironmentLabel,
    targetEnvironmentOptions,
    targetStepExtension,
}: EnvironmentPromotionTargetStepProps) => {
    const willCreateTarget = preview ? preview.existingTargetId == null : false;

    const linkCandidates = willCreateTarget && preview && onLinkTarget ? preview.linkCandidates || [] : [];

    return (
        <div className="space-y-4">
            <div className="space-y-2">
                <label className="text-sm font-medium" htmlFor="environment-promotion-target-select">
                    Target environment
                </label>

                <Select
                    onValueChange={(value) => onTargetEnvironmentIdChange(+value)}
                    value={targetEnvironmentId != null ? targetEnvironmentId.toString() : undefined}
                >
                    <SelectTrigger id="environment-promotion-target-select">
                        <SelectValue placeholder="Choose target environment..." />
                    </SelectTrigger>

                    <SelectContent>
                        {targetEnvironmentOptions.map((option) => (
                            <SelectItem key={option.id} value={option.id.toString()}>
                                {option.label}
                            </SelectItem>
                        ))}
                    </SelectContent>
                </Select>
            </div>

            {targetStepExtension}

            {isPreviewLoading && (
                <div className="flex items-center gap-2 text-sm text-muted-foreground">
                    <LoadingIcon />

                    <span>Loading preview…</span>
                </div>
            )}

            {isPreviewError && (
                <Alert variant="destructive">
                    <AlertTriangleIcon />

                    <AlertTitle>The preview could not be loaded</AlertTitle>

                    <AlertDescription>
                        {previewError instanceof Error ? previewError.message : 'Try another target environment.'}
                    </AlertDescription>
                </Alert>
            )}

            {preview && !isPreviewError && (
                <Badge
                    className="border-transparent"
                    label={willCreateTarget ? 'Will create' : `Will update ${preview.existingTargetName}`}
                    styleType={willCreateTarget ? 'success-outline' : 'warning-outline'}
                />
            )}

            {preview && !isPreviewError && linkCandidates.length > 0 && (
                <Alert>
                    <Link2Icon />

                    <AlertTitle>
                        {linkCandidates.length === 1
                            ? `"${linkCandidates[0].name}" already exists in ${targetEnvironmentLabel || 'the target environment'}`
                            : `Resources with this name already exist in ${targetEnvironmentLabel || 'the target environment'}`}
                    </AlertTitle>

                    <AlertDescription className="space-y-2">
                        <p>
                            It is not linked to this one, so promoting creates another one. Update it instead to link
                            it: this promotion and every later one then update it.
                        </p>

                        <div className="flex flex-wrap gap-2">
                            {linkCandidates.map((linkCandidate) => (
                                <Button
                                    disabled={isLinkTargetPending}
                                    key={linkCandidate.targetId}
                                    onClick={() => onLinkTarget?.(linkCandidate.targetId).catch(() => undefined)}
                                    size="sm"
                                    variant="outline"
                                >
                                    {linkCandidates.length === 1
                                        ? 'Update it instead'
                                        : `Update "${linkCandidate.name}" (id ${linkCandidate.targetId}) instead`}
                                </Button>
                            ))}
                        </div>
                    </AlertDescription>
                </Alert>
            )}
        </div>
    );
};

export default EnvironmentPromotionTargetStep;

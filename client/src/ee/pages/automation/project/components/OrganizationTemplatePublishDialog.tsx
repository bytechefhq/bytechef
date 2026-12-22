import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';
import LoadingIcon from '@/components/LoadingIcon';
import {MultiSelect} from '@/components/MultiSelect/MultiSelect';
import RequiredMark from '@/components/RequiredMark';
import {Alert, AlertDescription} from '@/components/ui/alert';
import {Label} from '@/components/ui/label';
import {Skeleton} from '@/components/ui/skeleton';
import {Textarea} from '@/components/ui/textarea';
import {useOrganizationTemplatePublishDialog} from '@/ee/pages/automation/project/components/hooks/useOrganizationTemplatePublishDialog';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {AlertTriangleIcon} from 'lucide-react';
import {useId} from 'react';

export interface OrganizationTemplatePublishDialogProps {
    defaultName: string;
    onClose: () => void;
    projectId: number;
    type: OrganizationTemplateType;
    workflowUuid?: string;
}

const formatSnapshotDate = (snapshotDate: number) => {
    const date = new Date(snapshotDate);

    return `${date.toLocaleDateString()} ${date.toLocaleTimeString()}`;
};

const OrganizationTemplatePublishDialog = ({
    defaultName,
    onClose,
    projectId,
    type,
    workflowUuid,
}: OrganizationTemplatePublishDialogProps) => {
    const id = useId();

    const {
        canPublish,
        canRepublish,
        canSaveDetails,
        categoryOptions,
        details,
        handleDetailsChange,
        handlePublishClick,
        handleRepublishClick,
        handleSaveDetailsClick,
        handleTryAgainClick,
        handleUnpublishConfirm,
        hasUnsavedDetails,
        isLoadError,
        isLoading,
        isMutationPending,
        isNameTooLong,
        isPublishPending,
        isRepublishPending,
        isTryAgainPending,
        isUnpublishPending,
        isUpdatePending,
        maxNameLength,
        organizationTemplate,
        publishRefusalReason,
        setShowUnpublishAlertDialog,
        showUnpublishAlertDialog,
    } = useOrganizationTemplatePublishDialog({defaultName, projectId, type, workflowUuid});

    const categoriesId = `${id}-categories`;
    const descriptionId = `${id}-description`;
    const nameErrorId = `${id}-name-error`;
    const nameId = `${id}-name`;
    const publishHintId = `${id}-publish-hint`;

    const isFormShown = !isLoading && !isLoadError;

    const publishHint =
        publishRefusalReason ?? (hasUnsavedDetails ? 'Save the changed details before you republish.' : undefined);

    const {sourceLastPublishedVersion, sourceProjectVersion = 0} = organizationTemplate ?? {};

    return (
        <Dialog onOpenChange={(open) => !open && !isMutationPending && onClose()} open>
            <DialogContent size="md">
                <DialogMain>
                    <DialogHeader
                        showCloseButton={!isMutationPending}
                        title={
                            type === OrganizationTemplateType.Project
                                ? 'Publish project to organization'
                                : 'Publish workflow to organization'
                        }
                    />

                    <DialogBody>
                        {isLoading && (
                            <>
                                <Skeleton className="h-20" />

                                <Skeleton className="h-9" />

                                <Skeleton className="h-20" />
                            </>
                        )}

                        {isLoadError && (
                            <div className="flex items-center justify-between gap-2">
                                <p className="text-sm">Couldn&apos;t load the template of this source.</p>

                                <Button
                                    disabled={isTryAgainPending}
                                    icon={isTryAgainPending ? <LoadingIcon /> : undefined}
                                    label="Try again"
                                    onClick={handleTryAgainClick}
                                    size="sm"
                                    variant="outline"
                                />
                            </div>
                        )}

                        {isFormShown && (
                            <>
                                {organizationTemplate && (
                                    <div className="space-y-1 text-sm">
                                        <p className="font-medium">
                                            {`Published from version ${sourceProjectVersion} on ${formatSnapshotDate(organizationTemplate.snapshotDate)}`}
                                        </p>

                                        {!!sourceLastPublishedVersion &&
                                            sourceLastPublishedVersion > sourceProjectVersion && (
                                                <p className="text-muted-foreground">
                                                    {`Version ${sourceLastPublishedVersion} has been published since.`}
                                                </p>
                                            )}
                                    </div>
                                )}

                                <Alert variant="warning">
                                    <AlertTriangleIcon />

                                    <AlertDescription>
                                        The definition is shared as is. Values typed into parameters, script code and
                                        agent prompts travel with it to every workspace in your organization.
                                    </AlertDescription>
                                </Alert>

                                {type === OrganizationTemplateType.Project && (
                                    <p className="text-sm text-muted-foreground">
                                        Data syncs and the project&apos;s own name and description are taken as they are
                                        now, not from the published version.
                                    </p>
                                )}

                                <fieldset className="space-y-4 border-0" disabled={isMutationPending}>
                                    <div className="space-y-2">
                                        <Label className="gap-0" htmlFor={nameId}>
                                            Name
                                            <RequiredMark />
                                        </Label>

                                        <Input
                                            aria-describedby={isNameTooLong ? nameErrorId : undefined}
                                            aria-invalid={isNameTooLong}
                                            id={nameId}
                                            onChange={(event) => handleDetailsChange({name: event.target.value})}
                                            value={details.name}
                                        />

                                        {isNameTooLong && (
                                            <p className="text-sm text-content-destructive" id={nameErrorId}>
                                                {`Name must not be longer than ${maxNameLength} characters`}
                                            </p>
                                        )}
                                    </div>

                                    <div className="space-y-2">
                                        <Label className="gap-0" htmlFor={descriptionId}>
                                            Description
                                            <RequiredMark />
                                        </Label>

                                        <Textarea
                                            className="min-h-[80px] text-sm"
                                            id={descriptionId}
                                            onChange={(event) => handleDetailsChange({description: event.target.value})}
                                            placeholder="Describe what this template does..."
                                            value={details.description}
                                        />
                                    </div>

                                    <div className="space-y-2">
                                        <Label htmlFor={categoriesId}>Categories</Label>

                                        <MultiSelect
                                            id={categoriesId}
                                            modalPopover
                                            onValueChange={(categories) => handleDetailsChange({categories})}
                                            options={categoryOptions}
                                            placeholder="Select categories"
                                            value={details.categories}
                                        />
                                    </div>
                                </fieldset>

                                {publishHint && (
                                    <p className="text-sm text-muted-foreground" id={publishHintId}>
                                        {publishHint}
                                    </p>
                                )}
                            </>
                        )}
                    </DialogBody>

                    {isFormShown && organizationTemplate ? (
                        <DialogFooter
                            startContent={
                                <Button
                                    disabled={isMutationPending}
                                    label="Unpublish"
                                    onClick={() => setShowUnpublishAlertDialog(true)}
                                    variant="destructiveGhost"
                                />
                            }
                        >
                            <Button
                                disabled={!canSaveDetails}
                                icon={isUpdatePending ? <LoadingIcon /> : undefined}
                                label="Save details"
                                onClick={handleSaveDetailsClick}
                                variant="outline"
                            />

                            <Button
                                aria-describedby={publishHint ? publishHintId : undefined}
                                disabled={!canRepublish}
                                icon={isRepublishPending ? <LoadingIcon /> : undefined}
                                label="Republish"
                                onClick={handleRepublishClick}
                            />
                        </DialogFooter>
                    ) : (
                        <DialogFooter>
                            <DialogCancelButton disabled={isMutationPending} />

                            {isFormShown && (
                                <Button
                                    aria-describedby={publishHint ? publishHintId : undefined}
                                    disabled={!canPublish}
                                    icon={isPublishPending ? <LoadingIcon /> : undefined}
                                    label="Publish"
                                    onClick={handlePublishClick}
                                />
                            )}
                        </DialogFooter>
                    )}
                </DialogMain>

                {showUnpublishAlertDialog && isFormShown && (
                    <AlertDialog
                        confirmLabel="Unpublish"
                        description="This removes the template for everyone in your organization. Projects and workflows already created from it stay as they are."
                        isPending={isUnpublishPending}
                        onCancel={() => setShowUnpublishAlertDialog(false)}
                        onConfirm={handleUnpublishConfirm}
                        open
                        title="Unpublish this template?"
                    />
                )}
            </DialogContent>
        </Dialog>
    );
};

export default OrganizationTemplatePublishDialog;

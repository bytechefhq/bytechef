import Button from '@/components/Button/Button';
import {Checkbox} from '@/components/ui/checkbox';
import {Label} from '@/components/ui/label';
import AppNeedChangeList from '@/pages/automation/apps/components/AppNeedChangeList';
import ByteChefAppSourceDifference from '@/pages/automation/apps/components/ByteChefAppSourceDifference';
import useAppWorkflowNames from '@/pages/automation/apps/hooks/useAppWorkflowNames';
import {
    ByteChefAppPublishSourceStateI,
    ByteChefAppPublishSourceType,
    toPublishSourceRevision,
} from '@/pages/automation/apps/hooks/useByteChefAppPublishSources';
import useShownRevisionChanges, {formatChangeCount} from '@/pages/automation/apps/hooks/useShownRevisionChanges';
import {diffAppNeeds} from '@/pages/automation/apps/utils/appNeeds';
import {useId, useMemo, useState} from 'react';

const describeComparison = ({
    acceptedSource,
    publishedProjectVersion,
    publishedSource,
    publishedSourceMissing,
}: ByteChefAppPublishSourceType) => {
    if (publishedSourceMissing) {
        return `The source of project version ${publishedProjectVersion} is no longer stored, so there is nothing to compare with. All of the accepted source is shown as new.`;
    }

    if (publishedProjectVersion == null) {
        return 'The app was never published, so all of it is new.';
    }

    return publishedSource === acceptedSource
        ? `The source is the same as in project version ${publishedProjectVersion}.`
        : `Compared with project version ${publishedProjectVersion}.`;
};

interface PublishSourceDifferenceProps {
    onShowFailed?: () => void;
    onShown?: () => void;
    publishSource: ByteChefAppPublishSourceType;
    workspaceId: string;
}

const PublishSourceDifference = ({onShowFailed, onShown, publishSource, workspaceId}: PublishSourceDifferenceProps) => {
    const {workflowLabel} = useAppWorkflowNames(workspaceId);

    const needChanges = useMemo(
        () => diffAppNeeds(publishSource.publishedNeeds, publishSource.acceptedNeeds, {workflowLabel}),
        [publishSource, workflowLabel]
    );

    return (
        <>
            <p className="text-content-neutral-secondary">{describeComparison(publishSource)}</p>

            <ByteChefAppSourceDifference
                currentSource={publishSource.acceptedSource}
                onShowFailed={onShowFailed}
                onShown={onShown}
                previousSource={publishSource.publishedSource}
            />

            {needChanges.length > 0 ? (
                <AppNeedChangeList changes={needChanges} />
            ) : (
                <p className="text-content-neutral-secondary">The needs of the app did not change.</p>
            )}
        </>
    );
};

export interface PublishSourceConfirmationI {
    checked: boolean;
    onCheckedChange: (checked: boolean) => void;
}

interface ByteChefAppPublishSourceProps {
    appName: string;
    confirmation?: PublishSourceConfirmationI;
    onOpenChange?: (open: boolean) => void;
    onShowFailed?: () => void;
    onShown?: () => void;
    open?: boolean;
    showFailed?: boolean;
    shown: boolean;
    sourceState?: ByteChefAppPublishSourceStateI;
    workspaceId: string;
}

const ByteChefAppPublishSource = ({
    appName,
    confirmation,
    onOpenChange,
    onShowFailed,
    onShown,
    open = true,
    showFailed = false,
    shown,
    sourceState,
    workspaceId,
}: ByteChefAppPublishSourceProps) => {
    const [opened, setOpened] = useState(open);

    const publishSource = sourceState?.publishSource;

    const revision = publishSource && toPublishSourceRevision(publishSource);

    const {changeCount} = useShownRevisionChanges(opened ? revision : undefined);

    const checkboxId = useId();
    const failedReasonId = useId();

    if (open && !opened) {
        setOpened(true);
    }

    return (
        <div className="mt-2 space-y-2">
            <p className="text-content-warning-primary" role="status">
                {changeCount > 0 &&
                    `This source changed while it was shown${formatChangeCount(changeCount)}. Read it again.`}
            </p>

            {sourceState?.failed && (
                <div className="flex items-center gap-2" role="alert">
                    <span className="text-content-destructive-primary">The source could not be loaded.</span>

                    <Button label="Retry" onClick={sourceState.retry} size="sm" type="button" variant="outline" />
                </div>
            )}

            {!sourceState?.failed && !publishSource && (
                <p className="text-content-neutral-secondary">Loading the source.</p>
            )}

            {onOpenChange && (
                <div className="flex items-center gap-2">
                    <Button
                        aria-expanded={open}
                        aria-label={`${open ? 'Hide' : 'Show'} the source of ${appName}`}
                        label={`${open ? 'Hide' : 'Show'} the source`}
                        onClick={() => onOpenChange(!open)}
                        size="sm"
                        type="button"
                        variant="outline"
                    />

                    {!open && !shown && !showFailed && (
                        <span className="text-content-warning-primary">Not opened yet.</span>
                    )}
                </div>
            )}

            {open && publishSource && (
                <PublishSourceDifference
                    key={revision}
                    onShowFailed={onShowFailed}
                    onShown={onShown}
                    publishSource={publishSource}
                    workspaceId={workspaceId}
                />
            )}

            {publishSource && publishSource.contentKey === null && (
                <p className="text-content-neutral-secondary">Somebody has read this source in the meantime.</p>
            )}

            {showFailed && (confirmation || !open) && (
                <p className="text-content-warning-primary" id={failedReasonId}>
                    {`This source could not be shown${confirmation ? ', so it cannot be confirmed' : ''}. ${onOpenChange ? 'Open it again or reload' : 'Reload'} the page.`}
                </p>
            )}

            {confirmation && publishSource?.contentKey && (
                <div className="flex items-center gap-2">
                    <Checkbox
                        aria-describedby={showFailed ? failedReasonId : undefined}
                        checked={confirmation.checked}
                        disabled={!shown}
                        id={checkboxId}
                        onCheckedChange={(checked) => confirmation.onCheckedChange(checked === true)}
                    />

                    <Label className="font-normal" htmlFor={checkboxId}>
                        I have read this source
                    </Label>
                </div>
            )}
        </div>
    );
};

export default ByteChefAppPublishSource;

import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import invalidateAppDraftQueries from '@/pages/automation/apps/utils/invalidateAppDraftQueries';
import {AppDraftQuery, useDiscardAppNeedsProposalMutation} from '@/shared/middleware/graphql';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useRef, useState} from 'react';

interface AppNeedsProposalNoticeProps {
    appDraft: Pick<AppDraftQuery['appDraft'], 'acceptedNeeds' | 'appId' | 'needsWithSchemasSha256' | 'proposal'>;
    onDiscarded?: () => void;
    onOpenNeeds?: () => void;
    unsavedChanges?: boolean;
}

const AppNeedsProposalNotice = ({
    appDraft,
    onDiscarded,
    onOpenNeeds,
    unsavedChanges = false,
}: AppNeedsProposalNoticeProps) => {
    const [discardedDate, setDiscardedDate] = useState<string | undefined>();
    const [proposalToDiscard, setProposalToDiscard] = useState<{date: string; needsSha256: string} | undefined>();

    const discardedTextRef = useRef<HTMLParagraphElement | null>(null);

    const queryClient = useQueryClient();

    const {acceptedNeeds, appId, needsWithSchemasSha256, proposal} = appDraft;

    const discardAppNeedsProposalMutation = useDiscardAppNeedsProposalMutation({
        onError: () => {
            setProposalToDiscard(undefined);

            void invalidateAppDraftQueries(queryClient);
        },
        onSuccess: () => {
            setDiscardedDate(proposalToDiscard?.date);
            setProposalToDiscard(undefined);

            onDiscarded?.();

            void invalidateAppDraftQueries(queryClient);
        },
    });

    const discarded = discardedDate !== undefined && (!proposal || discardedDate === String(proposal.proposedDate));

    useEffect(() => {
        if (discarded) {
            discardedTextRef.current?.focus();
        }
    }, [discarded]);

    if (discarded) {
        return (
            <p
                className="text-sm text-content-neutral-secondary outline-none"
                ref={discardedTextRef}
                role="status"
                tabIndex={-1}
            >
                The proposal was discarded.
            </p>
        );
    }

    if (!proposal) {
        return null;
    }

    const proposedBy = toVisibleName(proposal.proposedBy);

    const description = [
        `Discard the needs proposed by ${proposedBy}?`,
        acceptedNeeds ? 'The app keeps the needs accepted last.' : 'The app then needs nothing from ByteChef.',
        ...(unsavedChanges ? ['Your unsaved changes are lost too.'] : []),
        'This cannot be undone.',
    ].join(' ');

    return (
        <section
            aria-label="Proposed needs"
            className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-stroke-neutral-secondary p-3"
        >
            <p className="min-w-0 flex-1 text-sm break-words">
                {`Proposed over MCP by ${proposedBy} at ${new Date(proposal.proposedDate).toLocaleString()}. The app does not use these needs until a person accepts them.`}
            </p>

            <div className="flex gap-2">
                {onOpenNeeds && <Button label="Review needs" onClick={onOpenNeeds} variant="outline" />}

                <Button
                    disabled={discardAppNeedsProposalMutation.isPending}
                    label="Discard proposal"
                    onClick={() =>
                        setProposalToDiscard({
                            date: String(proposal.proposedDate),
                            needsSha256: needsWithSchemasSha256,
                        })
                    }
                    variant="outline"
                />
            </div>

            <AlertDialog
                confirmLabel="Discard"
                description={description}
                isPending={discardAppNeedsProposalMutation.isPending}
                onCancel={() => setProposalToDiscard(undefined)}
                onConfirm={() =>
                    proposalToDiscard &&
                    discardAppNeedsProposalMutation.mutate({
                        appId,
                        expectedNeedsSha256: proposalToDiscard.needsSha256,
                    })
                }
                open={!!proposalToDiscard}
                title="Discard proposal?"
            />
        </section>
    );
};

export default AppNeedsProposalNotice;

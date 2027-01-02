import AlertDialog from '@/components/AlertDialog';
import LoadingIcon from '@/components/LoadingIcon';
import AiSkillUsageList from '@/pages/automation/ai/skills/components/AiSkillUsageList';
import {useAiSkillUsagesQuery} from '@/shared/middleware/graphql';

interface AiSkillDeleteAlertDialogProps {
    isPending?: boolean;
    onClose: () => void;
    onDelete: () => void;
    skillId: string;
    version?: number;
}

const AiSkillDeleteAlertDialog = ({isPending, onClose, onDelete, skillId, version}: AiSkillDeleteAlertDialogProps) => {
    const {data, isError, isFetching} = useAiSkillUsagesQuery(
        version === undefined ? {id: skillId} : {id: skillId, version},
        {refetchOnWindowFocus: false, retry: false, staleTime: 0}
    );

    const usages = isFetching ? undefined : data?.aiSkillUsages;

    const usedByPublished = !!usages && usages.published.length + usages.hiddenPublishedCount > 0;
    const usedByDrafts = !!usages && usages.drafts.length + usages.hiddenDraftCount > 0;

    const deletedLabel = version === undefined ? 'the skill' : `version ${version}`;

    return (
        <AlertDialog
            confirmDisabled={isFetching}
            description={
                <span className="flex flex-col gap-3">
                    <span>{`This action cannot be undone. This will permanently delete ${deletedLabel}.`}</span>

                    {isFetching && (
                        <span className="flex items-center gap-2" role="status">
                            <LoadingIcon />
                            Checking where it is used...
                        </span>
                    )}

                    {!isFetching && isError && (
                        <span role="alert">
                            Could not check where it is used. Workflows that use it may be affected.
                        </span>
                    )}

                    {usedByPublished && (
                        <span>
                            {version === undefined
                                ? 'Published workflows keep using this skill.'
                                : 'Published workflows keep using this version.'}
                        </span>
                    )}

                    {usedByDrafts && (
                        <span>
                            {version === undefined
                                ? 'Drafts that use it will stop working until you remove it.'
                                : 'Drafts that pin it will stop working until you change the version.'}
                        </span>
                    )}
                </span>
            }
            isPending={isPending}
            onCancel={onClose}
            onConfirm={onDelete}
            open
        >
            {usages && (usedByPublished || usedByDrafts) && (
                <div className="max-h-60 overflow-y-auto">
                    <AiSkillUsageList usages={usages} />
                </div>
            )}
        </AlertDialog>
    );
};

export default AiSkillDeleteAlertDialog;

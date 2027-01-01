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
import LoadingIcon from '@/components/LoadingIcon';
import {Alert, AlertDescription} from '@/components/ui/alert';
import AiSkillFileChangeList from '@/pages/automation/ai/skills/components/AiSkillFileChangeList';
import {getFileLanguage} from '@/pages/automation/ai/skills/hooks/useAiSkillDetail';
import {AiSkillFileChangeI, AiSkillFileChangeType} from '@/pages/automation/ai/skills/utils/getAiSkillFileChanges';
import invalidateSkillQueries from '@/pages/automation/ai/skills/utils/invalidateSkillQueries';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import {useAcceptAiSkillUpdateMutation, useAiSkillUpdateQuery} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {TriangleAlertIcon} from 'lucide-react';
import {Suspense, lazy, useState} from 'react';
import {toast} from 'sonner';

const MonacoDiffEditorWrapper = lazy(() => import('@/shared/components/MonacoDiffEditorWrapper'));

interface AiSkillUpdateDialogProps {
    onClose: () => void;
    onUpdated: () => void;
    skillId: string;
    unsavedChanges: boolean;
}

const AiSkillUpdateDialog = ({onClose, onUpdated, skillId, unsavedChanges}: AiSkillUpdateDialogProps) => {
    const [selectedPath, setSelectedPath] = useState<string | undefined>();

    const queryClient = useQueryClient();

    const {data, error, isFetching, refetch} = useAiSkillUpdateQuery(
        {id: skillId},
        {gcTime: 0, refetchOnWindowFocus: false, retry: false, staleTime: 0}
    );

    const acceptAiSkillUpdateMutation = useAcceptAiSkillUpdateMutation({
        onError: (acceptError: Error) => {
            toast.error('Failed to update the skill', {description: acceptError.message});

            invalidateSkillQueries(queryClient);

            void refetch();
        },
        onSuccess: () => {
            invalidateSkillQueries(queryClient);

            toast.success('Skill updated');

            onUpdated();
            onClose();
        },
    });

    const update = isFetching || error ? undefined : data?.aiSkillUpdate;
    const files = update?.files ?? [];

    const changes: AiSkillFileChangeI[] = files.map(({binary, changeType, path}) => ({
        binary,
        changeType: changeType.toLowerCase() as AiSkillFileChangeType,
        path,
    }));

    const selectedFile = files.find((file) => file.path === selectedPath) ?? files[0];

    let warning: string | undefined;

    if (update?.editedSinceImport) {
        warning =
            'This skill was edited in ByteChef since the last import. The update replaces those edits. You can find them in the version history.';
    }

    if (unsavedChanges) {
        warning = `${warning ? `${warning} ` : ''}Your unsaved changes will be lost.`;
    }

    return (
        <Dialog onOpenChange={(isOpen) => !isOpen && onClose()} open>
            <DialogContent className="sm:w-[min(1400px,calc(100vw-4rem))]" size="xl">
                <DialogMain>
                    <DialogHeader
                        description="Check the changes from the repository before they become a new version."
                        title="Review update"
                    />

                    <DialogBody>
                        <div className="flex flex-col gap-4">
                            {isFetching && (
                                <div className="flex justify-center py-4">
                                    <LoadingIcon />
                                </div>
                            )}

                            {!!error && !isFetching && (
                                <p className="py-4 text-sm text-content-destructive">
                                    {error instanceof Error ? error.message : "Couldn't load the changes."}
                                </p>
                            )}

                            {update && warning && (
                                <Alert variant="warning">
                                    <TriangleAlertIcon />

                                    <AlertDescription>{warning}</AlertDescription>
                                </Alert>
                            )}

                            {update && !selectedFile && (
                                <p className="py-4 text-sm text-content-neutral-secondary">
                                    The skill already has the same files as the repository.
                                </p>
                            )}

                            {selectedFile && (
                                <div className="flex h-[60vh] gap-4">
                                    <div className="w-72 shrink-0 overflow-y-auto">
                                        <AiSkillFileChangeList
                                            changes={changes}
                                            onFileClick={setSelectedPath}
                                            selectedPath={selectedFile.path}
                                        />
                                    </div>

                                    <div className="min-w-0 flex-1">
                                        {selectedFile.binary ? (
                                            <p className="p-4 text-sm text-content-neutral-secondary">
                                                {`Binary file ${selectedFile.changeType.toLowerCase()}`}
                                            </p>
                                        ) : (
                                            <Suspense fallback={<MonacoEditorLoader />}>
                                                <MonacoDiffEditorWrapper
                                                    key={selectedFile.path}
                                                    language={
                                                        selectedFile.path.toLowerCase().endsWith('.md')
                                                            ? 'markdown'
                                                            : getFileLanguage(selectedFile.path)
                                                    }
                                                    modified={selectedFile.newContent ?? ''}
                                                    original={selectedFile.currentContent ?? ''}
                                                />
                                            </Suspense>
                                        )}
                                    </div>
                                </div>
                            )}
                        </div>
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        <Button
                            disabled={!update || acceptAiSkillUpdateMutation.isPending}
                            label={acceptAiSkillUpdateMutation.isPending ? 'Updating...' : 'Accept update'}
                            onClick={() =>
                                update &&
                                acceptAiSkillUpdateMutation.mutate({
                                    commitSha: update.commitSha,
                                    id: skillId,
                                    version: update.version,
                                })
                            }
                        />
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AiSkillUpdateDialog;

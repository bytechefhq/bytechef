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
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import invalidateAgentQueries from '@/pages/automation/agents/utils/invalidateAgentQueries';
import ProjectAppPublishReview from '@/pages/automation/apps/components/ProjectAppPublishReview';
import useProjectAppPublishReview from '@/pages/automation/apps/hooks/useProjectAppPublishReview';
import invalidateDataSyncQueries from '@/pages/automation/data-syncs/utils/invalidateDataSyncQueries';
import {PUBLISH_DESCRIPTION_PLACEHOLDER} from '@/shared/constants';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {Project} from '@/shared/middleware/automation/configuration';
import {usePublishProjectMutation} from '@/shared/mutations/automation/projects.mutations';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';
import {toast} from 'sonner';

const ProjectPublishDialog = ({onClose, project}: {onClose: () => void; project: Project}) => {
    const [description, setDescription] = useState<string | undefined>(undefined);

    const {captureProjectPublished} = useAnalytics();

    const {
        acknowledgedContentKeys,
        acknowledgedUnreadKeys,
        blocked,
        handlePublishError,
        reviewFailed,
        reviews,
        toggleContentKey,
        unreadSources,
    } = useProjectAppPublishReview(project.id);

    const queryClient = useQueryClient();

    const publishProjectMutation = usePublishProjectMutation({
        onError: (error) => void handlePublishError(error),
        onSuccess: () => {
            captureProjectPublished();

            void queryClient.invalidateQueries({
                queryKey: ProjectKeys.projects,
            });

            invalidateAgentQueries(queryClient);
            invalidateDataSyncQueries(queryClient);

            void queryClient.invalidateQueries({queryKey: ['projectApps']});

            toast('The project has been published.');

            onClose();
        },
    });

    return (
        <Dialog onOpenChange={() => onClose()} open={true}>
            <DialogContent size={unreadSources ? 'xl' : 'sm'}>
                <DialogMain>
                    <DialogHeader
                        description="Publish project to activate its workflows."
                        title={project.name ? `Publish Project ${project.name}` : 'Publish Project'}
                    />

                    <DialogBody>
                        <div className="flex flex-col space-y-2">
                            <Label>Description</Label>

                            <Textarea
                                className="h-28"
                                onChange={(event) => setDescription(event.target.value)}
                                placeholder={PUBLISH_DESCRIPTION_PLACEHOLDER}
                            />
                        </div>

                        <ProjectAppPublishReview
                            acknowledgedContentKeys={acknowledgedContentKeys}
                            onContentKeyChange={toggleContentKey}
                            reviewFailed={reviewFailed}
                            reviews={reviews}
                            unreadSources={unreadSources}
                        />
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        <Button
                            disabled={blocked}
                            label="Publish"
                            onClick={() =>
                                publishProjectMutation.mutate({
                                    id: project.id!,
                                    publishProjectRequest: {
                                        ...(acknowledgedContentKeys.length > 0 ? {acknowledgedContentKeys} : {}),
                                        ...(acknowledgedUnreadKeys.length > 0 ? {acknowledgedUnreadKeys} : {}),
                                        description,
                                    },
                                })
                            }
                        />
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default ProjectPublishDialog;

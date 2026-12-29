import {Dialog, DialogBody, DialogContent, DialogHeader, DialogMain} from '@/components/Dialog';
import {Label} from '@/components/ui/label';
import {RadioGroup, RadioGroupItem} from '@/components/ui/radio-group';
import {type AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {useAiHubChatSharing} from '@/ee/pages/automation/ai-hub/chats/hooks/useAiHubChatSharing';
import ResourceVisibilityPicker from '@/shared/components/visibility/ResourceVisibilityPicker';
import {AiHubChatParticipation} from '@/shared/middleware/graphql';

interface AiHubChatShareDialogProps {
    chat: AiHubChatI;
    onClose: () => void;
    workspaceId: number;
}

const AiHubChatShareDialog = ({chat, onClose, workspaceId}: AiHubChatShareDialogProps) => {
    const {
        changeGrantedUserIds,
        changeParticipation,
        changeVisibility,
        grantedUserIds,
        isLoading,
        isPending,
        isShared,
        participation,
        visibility,
        workspaceMembers,
    } = useAiHubChatSharing({chat, workspaceId});

    return (
        <Dialog onOpenChange={onClose} open={true}>
            <DialogContent>
                <DialogMain>
                    <DialogHeader description="Decide who in the workspace can open this chat." title="Share chat" />

                    <DialogBody>
                        <fieldset className="space-y-4 border-0 p-0" disabled={isLoading || isPending}>
                            <ResourceVisibilityPicker
                                grantedUserIds={grantedUserIds}
                                onGrantedUserIdsChange={changeGrantedUserIds}
                                onVisibilityChange={changeVisibility}
                                visibility={visibility}
                                workspaceMembers={workspaceMembers}
                            />

                            {isShared && (
                                <div className="space-y-2">
                                    <h4 className="text-sm font-medium" id="chat-participation-label">
                                        What they can do
                                    </h4>

                                    <RadioGroup
                                        aria-labelledby="chat-participation-label"
                                        onValueChange={(value) => changeParticipation(value as AiHubChatParticipation)}
                                        value={participation}
                                    >
                                        <div className="flex items-center space-x-2">
                                            <RadioGroupItem
                                                id="chat-participation-view"
                                                value={AiHubChatParticipation.View}
                                            />

                                            <Label className="font-normal" htmlFor="chat-participation-view">
                                                View only
                                            </Label>
                                        </div>

                                        <div className="flex items-center space-x-2">
                                            <RadioGroupItem
                                                id="chat-participation-participate"
                                                value={AiHubChatParticipation.Participate}
                                            />

                                            <Label className="font-normal" htmlFor="chat-participation-participate">
                                                View and send messages
                                            </Label>
                                        </div>
                                    </RadioGroup>
                                </div>
                            )}
                        </fieldset>

                        <div className="mt-4 space-y-2 text-sm text-muted-foreground">
                            <p>
                                People you share with see everything in this chat, including earlier messages and the
                                results of tools that ran with your access.
                            </p>

                            <p>
                                A message someone else sends runs with their own access. Its results are visible to
                                everyone who can open the chat, including what the assistant read from that
                                person&apos;s private memories or connections.
                            </p>

                            <p>Only you or an admin can approve or reject a pending tool call.</p>
                        </div>
                    </DialogBody>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AiHubChatShareDialog;

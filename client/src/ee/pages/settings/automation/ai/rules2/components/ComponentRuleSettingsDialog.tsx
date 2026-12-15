import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
    DialogTrigger,
} from '@/components/Dialog';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ComponentRuleSettingsSection from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsSection';
import useComponentRuleSettingsForm from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleSettingsForm';
import {SettingsIcon} from 'lucide-react';
import {type FocusEvent, useState} from 'react';

interface ComponentRuleSettingsDialogProps {
    workspaceId: string | null;
}

interface ComponentRuleSettingsDialogFormProps extends ComponentRuleSettingsDialogProps {
    onClose: () => void;
}

const ComponentRuleSettingsDialogForm = ({onClose, workspaceId}: ComponentRuleSettingsDialogFormProps) => {
    const form = useComponentRuleSettingsForm({onSuccess: onClose, workspaceId});

    return (
        <DialogMain>
            <DialogHeader
                description={
                    workspaceId === null
                        ? 'Applies to every workspace that has no settings of its own.'
                        : 'Applies to agents in this workspace.'
                }
                title="Rule Settings"
            />

            <DialogBody>
                <ComponentRuleSettingsSection form={form} workspaceId={workspaceId} />
            </DialogBody>

            <DialogFooter>
                <DialogCancelButton />

                <Button disabled={form.saveDisabled} label="Save" onClick={form.handleSave} />
            </DialogFooter>
        </DialogMain>
    );
};

const ComponentRuleSettingsDialog = ({workspaceId}: ComponentRuleSettingsDialogProps) => {
    const [open, setOpen] = useState(false);

    const handleTriggerFocus = (event: FocusEvent<HTMLButtonElement>) => {
        if (!event.currentTarget.matches(':focus-visible')) {
            event.preventDefault();
        }
    };

    return (
        <Dialog onOpenChange={setOpen} open={open}>
            <Tooltip>
                <TooltipTrigger asChild onFocus={handleTriggerFocus}>
                    <DialogTrigger asChild>
                        <Button aria-label="Rule Settings" icon={<SettingsIcon />} size="iconSm" variant="ghost" />
                    </DialogTrigger>
                </TooltipTrigger>

                <TooltipContent>Rule Settings</TooltipContent>
            </Tooltip>

            <DialogContent size="md">
                <ComponentRuleSettingsDialogForm onClose={() => setOpen(false)} workspaceId={workspaceId} />
            </DialogContent>
        </Dialog>
    );
};

export default ComponentRuleSettingsDialog;

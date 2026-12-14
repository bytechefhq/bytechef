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
import ComponentRuleSettingsSection from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsSection';
import useComponentRuleSettingsForm from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleSettingsForm';
import {SlidersHorizontalIcon} from 'lucide-react';
import {useState} from 'react';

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

    return (
        <Dialog onOpenChange={setOpen} open={open}>
            <DialogTrigger asChild>
                <Button icon={<SlidersHorizontalIcon />} label="Rule Settings" size="sm" variant="outline" />
            </DialogTrigger>

            <DialogContent size="md">
                <ComponentRuleSettingsDialogForm onClose={() => setOpen(false)} workspaceId={workspaceId} />
            </DialogContent>
        </Dialog>
    );
};

export default ComponentRuleSettingsDialog;

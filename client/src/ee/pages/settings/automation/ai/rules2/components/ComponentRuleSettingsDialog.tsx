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
import ComponentRuleSettingsForms from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsForms';
import {SlidersHorizontalIcon} from 'lucide-react';

interface ComponentRuleSettingsDialogProps {
    workspaceId?: string;
}

const ComponentRuleSettingsDialog = ({workspaceId}: ComponentRuleSettingsDialogProps) => (
    <Dialog>
        <DialogTrigger asChild>
            <Button icon={<SlidersHorizontalIcon />} label="Rule Settings" size="sm" variant="outline" />
        </DialogTrigger>

        <DialogContent size="lg">
            <DialogMain>
                <DialogHeader
                    description="Observe mode and how long an approval waits for a decision."
                    title="Rule Settings"
                />

                <DialogBody>
                    <ComponentRuleSettingsForms workspaceId={workspaceId} />
                </DialogBody>

                <DialogFooter>
                    <DialogCancelButton label="Close" />
                </DialogFooter>
            </DialogMain>
        </DialogContent>
    </Dialog>
);

export default ComponentRuleSettingsDialog;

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
import {Input} from '@/components/ui/input';
import AssetFileDetailSheet from '@/pages/automation/asset-files/components/AssetFileDetailSheet';

interface AssetFileDialogsProps {
    fileIdToDelete: string | null;
    fileIdToRename: string | null;
    onDeleteCancel: () => void;
    onDeleteConfirm: () => void;
    onRenameClose: () => void;
    onRenameSubmit: () => void;
    onRenameValueChange: (value: string) => void;
    renameValue: string;
}

const AssetFileDialogs = ({
    fileIdToDelete,
    fileIdToRename,
    onDeleteCancel,
    onDeleteConfirm,
    onRenameClose,
    onRenameSubmit,
    onRenameValueChange,
    renameValue,
}: AssetFileDialogsProps) => (
    <>
        <AssetFileDetailSheet />

        <AlertDialog onCancel={onDeleteCancel} onConfirm={onDeleteConfirm} open={fileIdToDelete !== null} />

        <Dialog
            onOpenChange={(open) => {
                if (!open) {
                    onRenameClose();
                }
            }}
            open={fileIdToRename !== null}
        >
            <DialogContent>
                <DialogMain>
                    <DialogHeader description="Enter a new name for this file." title="Rename File" />

                    <DialogBody>
                        <Input
                            autoFocus
                            onChange={(event) => onRenameValueChange(event.target.value)}
                            placeholder="Enter new file name"
                            value={renameValue}
                        />
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        <Button disabled={!renameValue.trim()} onClick={onRenameSubmit}>
                            Rename
                        </Button>
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    </>
);

export default AssetFileDialogs;

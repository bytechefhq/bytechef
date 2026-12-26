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
import {Input} from '@/components/Input/Input';
import {Label} from '@/components/ui/label';
import {FileText, Loader2, X} from 'lucide-react';
import {useState} from 'react';

import useImportDataTableCsvDialog from '../hooks/useImportDataTableCsvDialog';

const ImportDataTableCsvDialog = () => {
    const [importFile, setImportFile] = useState<File | null>(null);

    const {fileColumnNames, handleImport, handleOpenChange, isPending, linkColumnNames, open} =
        useImportDataTableCsvDialog();

    const handleDialogOpenChange = (nextOpen: boolean) => {
        handleOpenChange(nextOpen);

        if (!nextOpen) {
            setImportFile(null);
        }
    };

    const handleImportClick = async () => {
        if (!importFile) return;

        const text = await importFile.text();

        handleImport(text);
        setImportFile(null);
    };

    return (
        <Dialog onOpenChange={handleDialogOpenChange} open={open}>
            <DialogContent>
                <DialogMain>
                    <DialogHeader description="Upload a CSV file to add rows to this table." title="Import CSV" />

                    <DialogBody>
                        <div className="flex flex-col gap-1.5">
                            <Label htmlFor="csvFile">CSV file</Label>

                            <Input
                                accept=".csv,text/csv"
                                className="bg-background"
                                id="csvFile"
                                onChange={(event) => {
                                    const file = event.target.files?.[0] ?? null;

                                    setImportFile(file);
                                }}
                                type="file"
                            />

                            {importFile && (
                                <div className="pt-1">
                                    <div className="flex items-center justify-between rounded-md border p-2">
                                        <div className="flex items-center gap-2">
                                            <FileText className="h-4 w-4 text-muted-foreground" />

                                            <span className="text-sm">{importFile.name}</span>

                                            <span className="text-xs text-muted-foreground">
                                                ({(importFile.size / 1024).toFixed(1)} KB)
                                            </span>
                                        </div>

                                        <Button
                                            className="size-6"
                                            icon={<X className="size-3" />}
                                            onClick={() => setImportFile(null)}
                                            type="button"
                                            variant="ghost"
                                        />
                                    </div>
                                </div>
                            )}

                            {fileColumnNames.length > 0 && (
                                <p className="pt-1 text-sm text-muted-foreground">
                                    {`Leave out these file columns: ${fileColumnNames.join(', ')}`}
                                </p>
                            )}

                            {linkColumnNames.length > 0 && (
                                <p className="pt-1 text-sm text-muted-foreground">
                                    {`Row ids differ between environments. Include ${linkColumnNames
                                        .map((name) => `${name}.externalId`)
                                        .join(', ')} columns to link rows reliably.`}
                                </p>
                            )}
                        </div>
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        <Button
                            disabled={!importFile || isPending}
                            icon={isPending ? <Loader2 className="animate-spin" /> : undefined}
                            label={isPending ? 'Importing…' : 'Import'}
                            onClick={handleImportClick}
                        />
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default ImportDataTableCsvDialog;

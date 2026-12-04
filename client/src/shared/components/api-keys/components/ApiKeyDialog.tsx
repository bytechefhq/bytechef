import Button from '@/components/Button/Button';
import CopyButton from '@/components/CopyButton/CopyButton';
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
import {Input} from '@/components/Input/Input';
import {Form, FormControl, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import useApiKeys from '@/shared/components/api-keys/hooks/useApiKeys';
import {useApiKeysStore} from '@/shared/components/api-keys/stores/useApiKeysStore';
import {zodResolver} from '@hookform/resolvers/zod';
import {ReactNode, useState} from 'react';
import {useForm} from 'react-hook-form';
import {z} from 'zod';
import {useShallow} from 'zustand/react/shallow';

const formSchema = z.object({
    name: z.string().min(2, {
        message: 'Name must be at least 2 characters.',
    }),
});

interface ApiKeyDialogProps {
    triggerNode?: ReactNode;
}

const ApiKeyDialog = ({triggerNode}: ApiKeyDialogProps) => {
    const [isOpen, setIsOpen] = useState(!triggerNode);

    const {currentApiKey, secretKey, setCurrentApiKey, setSecretKey, setShowEditDialog} = useApiKeysStore(
        useShallow((state) => ({
            currentApiKey: state.currentApiKey,
            secretKey: state.secretKey,
            setCurrentApiKey: state.setCurrentApiKey,
            setSecretKey: state.setSecretKey,
            setShowEditDialog: state.setShowEditDialog,
        }))
    );

    const {handleSave} = useApiKeys();

    const form = useForm<z.infer<typeof formSchema>>({
        defaultValues: {
            name: currentApiKey?.name || '',
        },
        resolver: zodResolver(formSchema),
    });

    const {control, getValues, handleSubmit, reset} = form;

    function closeDialog() {
        reset();
        setCurrentApiKey(undefined);
        setShowEditDialog(false);
        setSecretKey(undefined);
        setIsOpen(false);
    }

    function saveApiKey() {
        handleSave({
            ...currentApiKey,
            ...getValues(),
        });
    }

    return (
        <Dialog
            onOpenChange={(isOpen) => {
                if (isOpen) {
                    setIsOpen(isOpen);
                } else {
                    closeDialog();
                }
            }}
            open={isOpen}
        >
            {triggerNode && <DialogTrigger asChild>{triggerNode}</DialogTrigger>}

            <DialogContent aria-describedby={undefined}>
                <DialogMain>
                    <DialogHeader
                        title={`${secretKey ? 'Save your' : currentApiKey?.id ? 'Edit' : 'Create'} API Key`}
                    />

                    <Form {...form}>
                        <form className="flex min-h-0 flex-1 flex-col" onSubmit={handleSubmit(saveApiKey)}>
                            <DialogBody>
                                {secretKey ? (
                                    <div className="space-y-4">
                                        <p className="text-sm">
                                            Please save this secret key somewhere safe and accessible. For security
                                            reasons, you won&apos;t be able to view it again through your ByteChef
                                            account. If you lose this secret key, you&apos;ll need to generate a new
                                            one.
                                        </p>

                                        <div className="flex space-x-1">
                                            <Input readOnly={true} value={secretKey} />

                                            <CopyButton
                                                copiedMessage="The secret API key is copied."
                                                label="Copy"
                                                value={secretKey}
                                            />
                                        </div>
                                    </div>
                                ) : (
                                    <FormField
                                        control={control}
                                        name="name"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Name</FormLabel>

                                                <FormControl>
                                                    <Input {...field} />
                                                </FormControl>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />
                                )}
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton label={secretKey ? 'Done' : 'Cancel'} />

                                {!secretKey && (
                                    <Button label={currentApiKey?.id ? 'Save' : 'Create API Key'} type="submit" />
                                )}
                            </DialogFooter>
                        </form>
                    </Form>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default ApiKeyDialog;

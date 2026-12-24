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
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {TrustedLogin} from '@/ee/shared/middleware/embedded/security';
import {
    useCreateTrustedLoginMutation,
    useUpdateTrustedLoginMutation,
} from '@/ee/shared/mutations/embedded/trustedLogins.mutations';
import {TrustedLoginKeys} from '@/ee/shared/queries/embedded/trustedLogins.queries';
import {zodResolver} from '@hookform/resolvers/zod';
import {useQueryClient} from '@tanstack/react-query';
import {useForm} from 'react-hook-form';
import {z} from 'zod';

const formSchema = z.object({
    externalUserIdClaim: z.string().trim().min(1, {
        message: 'External user ID claim is required.',
    }),
    issuerUri: z.url({message: 'Issuer URL must be a full address, such as https://login.example.com.'}),
    name: z.string().trim().min(2, {
        message: 'Name must be at least 2 characters.',
    }),
});

interface TrustedLoginDialogProps {
    onClose: () => void;
    trustedLogin?: TrustedLogin;
}

const TrustedLoginDialog = ({onClose, trustedLogin}: TrustedLoginDialogProps) => {
    const form = useForm<z.infer<typeof formSchema>>({
        defaultValues: {
            externalUserIdClaim: trustedLogin?.externalUserIdClaim || '',
            issuerUri: trustedLogin?.issuerUri || '',
            name: trustedLogin?.name || '',
        },
        resolver: zodResolver(formSchema),
    });

    const {control, handleSubmit} = form;

    const queryClient = useQueryClient();

    const onSuccess = () => {
        void queryClient.invalidateQueries({
            queryKey: TrustedLoginKeys.trustedLogins,
        });

        onClose();
    };

    const createTrustedLoginMutation = useCreateTrustedLoginMutation({onSuccess});
    const updateTrustedLoginMutation = useUpdateTrustedLoginMutation({onSuccess});

    const isPending = createTrustedLoginMutation.isPending || updateTrustedLoginMutation.isPending;

    const saveTrustedLogin = (values: z.infer<typeof formSchema>) => {
        if (trustedLogin) {
            updateTrustedLoginMutation.mutate({...trustedLogin, ...values});
        } else {
            createTrustedLoginMutation.mutate(values);
        }
    };

    return (
        <Dialog onOpenChange={(open) => !open && onClose()} open>
            <DialogContent>
                <DialogMain>
                    <Form {...form}>
                        <form className="flex min-h-0 flex-1 flex-col" onSubmit={handleSubmit(saveTrustedLogin)}>
                            <DialogHeader title={trustedLogin ? 'Edit Trusted Login' : 'Create Trusted Login'} />

                            <DialogBody className="space-y-4">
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

                                <FormField
                                    control={control}
                                    name="issuerUri"
                                    render={({field}) => (
                                        <FormItem>
                                            <FormLabel>Issuer URL</FormLabel>

                                            <FormControl>
                                                <Input placeholder="https://login.example.com" {...field} />
                                            </FormControl>

                                            <FormDescription>
                                                Exactly as it stands in the iss claim of the access tokens. ByteChef
                                                reads the public keys of the login from this address.
                                            </FormDescription>

                                            <FormMessage />
                                        </FormItem>
                                    )}
                                />

                                <FormField
                                    control={control}
                                    name="externalUserIdClaim"
                                    render={({field}) => (
                                        <FormItem>
                                            <FormLabel>External user ID claim</FormLabel>

                                            <FormControl>
                                                <Input {...field} />
                                            </FormControl>

                                            <FormDescription>
                                                The access token claim that holds the connected user&apos;s external ID.
                                                Use sub only if it holds the same ID your signing keys use.
                                            </FormDescription>

                                            <FormMessage />
                                        </FormItem>
                                    )}
                                />
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton label="Cancel" />

                                <Button disabled={isPending} type="submit">
                                    {trustedLogin ? 'Save' : 'Create Trusted Login'}
                                </Button>
                            </DialogFooter>
                        </form>
                    </Form>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default TrustedLoginDialog;

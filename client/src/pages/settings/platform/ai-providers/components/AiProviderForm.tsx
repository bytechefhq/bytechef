import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {AiProvider} from '@/shared/middleware/platform/configuration';
import {useUpdateAiProviderMutation} from '@/shared/mutations/platform/aiProvider.mutations';
import {AI_DEFAULT_MODEL_QUERY_KEY, AiProviderKeys} from '@/shared/queries/platform/aiProviders.queries';
import {WorkflowNodeOptionKeys} from '@/shared/queries/platform/workflowNodeOptions.queries';
import {zodResolver} from '@hookform/resolvers/zod';
import {useQueryClient} from '@tanstack/react-query';
import {useForm} from 'react-hook-form';
import {z} from 'zod';

const AiProviderForm = ({
    aiProvider,
    environment,
    onClose,
    showCancel = false,
}: {
    aiProvider: AiProvider;
    environment: number;
    onClose: () => void;
    showCancel: boolean;
}) => {
    const requiresApiKey = aiProvider.requiresApiKey ?? true;
    const requiresEndpoint = aiProvider.requiresEndpoint ?? false;

    const maskedApiKey = aiProvider.apiKey || '';
    const sendsUrl = !requiresApiKey || requiresEndpoint;

    const formSchema = z.object({
        apiKey: requiresApiKey ? z.string().min(1, {message: 'API Key is required.'}) : z.string().optional(),
        url: requiresEndpoint ? z.string().min(1, {message: 'Endpoint is required.'}) : z.string().optional(),
    });

    const form = useForm<z.infer<typeof formSchema>>({
        defaultValues: {
            apiKey: maskedApiKey,
            url: aiProvider.url ?? '',
        },
        resolver: zodResolver(formSchema),
    });

    const queryClient = useQueryClient();

    const updateAiProviderMutation = useUpdateAiProviderMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: AiProviderKeys.aiProviders(environment),
            });
            void queryClient.invalidateQueries({
                queryKey: WorkflowNodeOptionKeys.workflowNodeOptions,
            });
            void queryClient.invalidateQueries({
                queryKey: AI_DEFAULT_MODEL_QUERY_KEY,
            });

            onClose();
        },
    });

    function handleSubmit(values: z.infer<typeof formSchema>) {
        updateAiProviderMutation.mutate({
            environment,
            id: aiProvider.id!,
            updateAiProviderRequest: {
                ...(values.apiKey !== maskedApiKey && {apiKey: values.apiKey || ''}),
                ...(sendsUrl && {url: values.url}),
            },
        });
    }

    return (
        <Form {...form}>
            <form className="max-w-xl space-y-4" onSubmit={form.handleSubmit(handleSubmit)}>
                {!requiresApiKey ? (
                    <>
                        <FormField
                            control={form.control}
                            name="url"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>Base URL</FormLabel>

                                    <FormControl>
                                        <Input placeholder="http://localhost:11434" {...field} />
                                    </FormControl>

                                    <FormDescription>
                                        The base URL of your Ollama server. Leave blank to use http://localhost:11434.
                                    </FormDescription>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        <FormField
                            control={form.control}
                            name="apiKey"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>API Key</FormLabel>

                                    <FormControl>
                                        <Input placeholder="Optional" type="password" {...field} />
                                    </FormControl>

                                    <FormDescription>
                                        Sent as a bearer token, for an Ollama server behind an authenticating proxy or
                                        Ollama&apos;s hosted API. Clear it to remove the saved key.
                                    </FormDescription>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />
                    </>
                ) : (
                    <>
                        <FormField
                            control={form.control}
                            name="apiKey"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>API Key</FormLabel>

                                    <FormControl>
                                        <Input placeholder="API Key" {...field} />
                                    </FormControl>

                                    <FormDescription>This is your AI provider&apos;s API key.</FormDescription>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        {requiresEndpoint && (
                            <FormField
                                control={form.control}
                                name="url"
                                render={({field}) => (
                                    <FormItem>
                                        <FormLabel>Endpoint</FormLabel>

                                        <FormControl>
                                            <Input placeholder="https://<resource>.openai.azure.com" {...field} />
                                        </FormControl>

                                        <FormDescription>Your Azure OpenAI resource endpoint.</FormDescription>

                                        <FormMessage />
                                    </FormItem>
                                )}
                            />
                        )}
                    </>
                )}

                <div className="flex gap-1">
                    {showCancel && (
                        <Button onClick={onClose} variant="outline">
                            Cancel
                        </Button>
                    )}

                    <Button type="submit">Save</Button>
                </div>
            </form>
        </Form>
    );
};

export default AiProviderForm;

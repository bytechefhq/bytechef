import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Form, FormControl, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {Textarea} from '@/components/ui/textarea';
import {PUBLISH_DESCRIPTION_PLACEHOLDER} from '@/shared/constants';
import {zodResolver} from '@hookform/resolvers/zod';
import {SendIcon} from 'lucide-react';
import {ReactNode, useEffect, useState} from 'react';
import {useForm} from 'react-hook-form';
import {twMerge} from 'tailwind-merge';
import * as z from 'zod';

const formSchema = z.object({
    description: z.string().max(256).optional(),
});

interface PublishPopoverProps {
    children?: ReactNode;
    contentClassName?: string;
    disabled?: boolean;
    disabledTooltip?: string;
    isPending: boolean;
    onOpenChange?: (open: boolean) => void;
    onPublishSubmit: ({description, onSuccess}: {description?: string; onSuccess: () => void}) => void;
    open?: boolean;
    submitButtonClassName?: string;
    submitDisabled?: boolean;
    title: string;
    tooltip: string;
    triggerButtonClassName?: string;
}

const PublishPopover = ({
    children,
    contentClassName,
    disabled,
    disabledTooltip,
    isPending,
    onOpenChange,
    onPublishSubmit,
    open: controlledOpen,
    submitButtonClassName,
    submitDisabled,
    title,
    tooltip,
    triggerButtonClassName,
}: PublishPopoverProps) => {
    const [internalOpen, setInternalOpen] = useState(false);

    const open = controlledOpen ?? internalOpen;

    const setOpen = (nextOpen: boolean) => {
        setInternalOpen(nextOpen);

        onOpenChange?.(nextOpen);
    };

    const form = useForm<z.infer<typeof formSchema>>({
        resolver: zodResolver(formSchema),
    });

    const {control, handleSubmit, reset} = form;

    const handlePublish = ({description}: {description?: string}) => {
        onPublishSubmit({
            description,
            onSuccess: () => {
                reset();
                setOpen(false);
            },
        });
    };

    useEffect(() => {
        if (disabled && controlledOpen) {
            onOpenChange?.(false);
        }
    }, [controlledOpen, disabled, onOpenChange]);

    if (disabled) {
        return (
            <Tooltip>
                <TooltipTrigger asChild>
                    <span className="inline-flex">
                        <Button
                            className="rounded-r-none"
                            disabled
                            icon={<SendIcon />}
                            id="publish-button"
                            label="Publish"
                            variant="outline"
                        />
                    </span>
                </TooltipTrigger>

                <TooltipContent>{disabledTooltip || 'No changes to publish'}</TooltipContent>
            </Tooltip>
        );
    }

    return (
        <Popover onOpenChange={setOpen} open={open}>
            <Tooltip>
                <PopoverTrigger asChild>
                    <TooltipTrigger asChild>
                        <Button
                            className={twMerge(
                                'data-[state=open]:border-stroke-brand-secondary data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary',
                                triggerButtonClassName
                            )}
                            icon={<SendIcon />}
                            id="publish-button"
                            label="Publish"
                            variant="outline"
                        />
                    </TooltipTrigger>
                </PopoverTrigger>

                <TooltipContent>{tooltip}</TooltipContent>
            </Tooltip>

            <PopoverContent
                align="end"
                className={twMerge(
                    'flex h-full max-h-[var(--radix-popover-content-available-height)] w-96 flex-col justify-between space-y-4 overflow-y-auto',
                    contentClassName
                )}
                id="publish-popover"
            >
                <Form {...form}>
                    <form className="flex flex-col gap-4" onSubmit={handleSubmit(handlePublish)}>
                        <h3 className="font-semibold">{title}</h3>

                        <div className="flex-1">
                            <FormField
                                control={control}
                                name="description"
                                render={({field}) => (
                                    <FormItem>
                                        <FormLabel>Description</FormLabel>

                                        <FormControl>
                                            <Textarea
                                                className="h-28"
                                                placeholder={PUBLISH_DESCRIPTION_PLACEHOLDER}
                                                {...field}
                                            ></Textarea>
                                        </FormControl>

                                        <FormMessage />
                                    </FormItem>
                                )}
                            />
                        </div>

                        {children}

                        <div className="flex justify-end">
                            <Button
                                aria-label="Publish button"
                                className={submitButtonClassName}
                                disabled={isPending || submitDisabled}
                                icon={isPending ? <LoadingIcon /> : undefined}
                                label="Publish"
                                size="sm"
                                type="submit"
                            />
                        </div>
                    </form>
                </Form>
            </PopoverContent>
        </Popover>
    );
};

export default PublishPopover;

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
import {ScrollArea} from '@/components/ui/scroll-area';
import {McpComponent} from '@/shared/middleware/graphql';
import {Loader2Icon} from 'lucide-react';
import {ReactNode, useMemo} from 'react';

export interface McpComponentDialogProps {
    mcpComponent?: McpComponent;
    mcpServerId: string;
    mode?: 'components' | 'servers';
    onOpenChange?: (open: boolean) => void;
    open?: boolean;
    triggerNode?: ReactNode;
}

interface McpComponentDialogShellProps {
    children: ReactNode;
    currentStep: 'components' | 'servers' | 'tools';
    editing: boolean;
    isSavePending?: boolean;
    onBack: () => void;
    onOpenChange: (open: boolean) => void;
    onSave: () => void;
    open?: boolean;
    saveDisabled?: boolean;
    selectedComponent?: {name?: string | null; title?: string | null} | null;
    selectedToolCount: number;
    triggerNode?: ReactNode;
}

const McpComponentDialogShell = ({
    children,
    currentStep,
    editing,
    isSavePending,
    onBack,
    onOpenChange,
    onSave,
    open,
    saveDisabled = false,
    selectedComponent,
    selectedToolCount,
    triggerNode,
}: McpComponentDialogShellProps) => {
    const {description, title} = useMemo(() => {
        if (currentStep === 'components') {
            return {
                description: 'Choose a component to add to your MCP server.',
                title: 'Select Component',
            };
        }

        if (currentStep === 'servers') {
            return {
                description: 'Choose a known MCP server, or connect to any other MCP server by its URL.',
                title: 'Select MCP Server',
            };
        }

        const componentLabel = selectedComponent?.title || selectedComponent?.name;

        if (editing) {
            return {
                description: 'Modify the tools enabled for this component.',
                title: `Edit Tools for ${componentLabel}`,
            };
        }

        return {
            description: 'Select the tools you want to enable for this component.',
            title: `Select Tools from ${componentLabel}`,
        };
    }, [currentStep, editing, selectedComponent]);

    return (
        <Dialog onOpenChange={onOpenChange} open={open}>
            {triggerNode && <DialogTrigger asChild>{triggerNode}</DialogTrigger>}

            <DialogContent size="lg">
                <DialogMain>
                    <DialogHeader description={description} title={title} />

                    <DialogBody>
                        {currentStep !== 'tools' ? (
                            children
                        ) : (
                            <ScrollArea className="max-h-[60vh]">{children}</ScrollArea>
                        )}
                    </DialogBody>

                    <DialogFooter
                        startContent={
                            currentStep === 'tools' && (
                                <span className="text-sm text-muted-foreground">
                                    {selectedToolCount} tool{selectedToolCount !== 1 ? 's' : ''} selected
                                </span>
                            )
                        }
                    >
                        {currentStep === 'tools' && (
                            <>
                                <DialogCancelButton />

                                {!editing && <Button label="Back" onClick={onBack} variant="outline" />}

                                <Button
                                    disabled={selectedToolCount === 0 || isSavePending || saveDisabled}
                                    icon={isSavePending ? <Loader2Icon className="animate-spin" /> : undefined}
                                    label={editing ? 'Update' : 'Save'}
                                    onClick={onSave}
                                />
                            </>
                        )}
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default McpComponentDialogShell;

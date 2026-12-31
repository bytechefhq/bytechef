import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuShortcut,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {useShowNodeShortcuts} from '@/pages/platform/workflow-editor/hooks/useNodeCommandsActive';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {getWorkflowNodeMenuItems} from '@/pages/platform/workflow-editor/utils/getWorkflowNodeMenuItems';
import {NodeDataType} from '@/shared/types';
import {ReactNode, useMemo} from 'react';

interface WorkflowNodeDropdownMenuProps {
    canPaste?: boolean;
    data: NodeDataType;
    hasSavedPosition: boolean;
    onCopy?: () => void;
    onCut?: () => void;
    onDelete: () => void;
    onInfo?: () => void;
    onOpenChange?: (open: boolean) => void;
    onPaste?: () => void;
    onRename: () => void;
    onResetPosition: () => void;
    onSwitch: () => void;
    onToggleDisabled?: () => void;
    showCopyAction?: boolean;
    showCutAction?: boolean;
    showDeleteAction?: boolean;
    showDisableAction?: boolean;
    showInfoAction?: boolean;
    showRenameAction?: boolean;
    showReplaceAction?: boolean;
    trigger: ReactNode;
}

const WorkflowNodeDropdownMenu = ({
    canPaste = false,
    data,
    hasSavedPosition,
    onCopy,
    onCut,
    onDelete,
    onInfo,
    onOpenChange,
    onPaste,
    onRename,
    onResetPosition,
    onSwitch,
    onToggleDisabled,
    showCopyAction = false,
    showCutAction = false,
    showDeleteAction = false,
    showDisableAction = false,
    showInfoAction = false,
    showRenameAction = false,
    showReplaceAction = false,
    trigger,
}: WorkflowNodeDropdownMenuProps) => {
    const copiedNode = useWorkflowEditorStore((state) => state.copiedNode);

    const readOnly = useWorkflowEditorReadOnly();

    const showShortcuts = useShowNodeShortcuts(data.workflowNodeName);

    const menuItems = useMemo(() => {
        const workflowNodeMenuItems = getWorkflowNodeMenuItems({
            canPaste,
            copiedNode,
            data,
            hasSavedPosition,
            onCopy,
            onCut,
            onDelete,
            onInfo,
            onPaste,
            onRename,
            onResetPosition,
            onSwitch,
            onToggleDisabled,
            showCopyAction,
            showCutAction,
            showDeleteAction,
            showDisableAction,
            showInfoAction,
            showRenameAction,
            showReplaceAction,
            showShortcuts,
        });

        return readOnly
            ? workflowNodeMenuItems.filter((workflowNodeMenuItem) => workflowNodeMenuItem.key === 'info')
            : workflowNodeMenuItems;
    }, [
        canPaste,
        copiedNode,
        data,
        hasSavedPosition,
        onCopy,
        onCut,
        onDelete,
        onInfo,
        onPaste,
        onRename,
        onResetPosition,
        onSwitch,
        onToggleDisabled,
        readOnly,
        showCopyAction,
        showCutAction,
        showDeleteAction,
        showDisableAction,
        showInfoAction,
        showRenameAction,
        showReplaceAction,
        showShortcuts,
    ]);

    return (
        <DropdownMenu modal={false} onOpenChange={onOpenChange}>
            <DropdownMenuTrigger asChild>{trigger}</DropdownMenuTrigger>

            <DropdownMenuContent
                align="start"
                className="w-workflow-node-context-menu-width"
                onCloseAutoFocus={(event) => event.preventDefault()}
                side="right"
            >
                {menuItems.map((menuItem) =>
                    menuItem.type === 'separator' ? (
                        <DropdownMenuSeparator key={menuItem.key} />
                    ) : (
                        <DropdownMenuItem
                            className={menuItem.key === 'paste' ? 'w-full' : undefined}
                            key={menuItem.key}
                            onSelect={menuItem.onSelect}
                            variant={menuItem.variant}
                        >
                            {menuItem.key === 'paste' ? (
                                menuItem.label
                            ) : (
                                <>
                                    {menuItem.icon}
                                    {menuItem.label}
                                </>
                            )}

                            {menuItem.shortcut && (
                                <DropdownMenuShortcut aria-hidden className="shrink-0">
                                    {menuItem.shortcut}
                                </DropdownMenuShortcut>
                            )}
                        </DropdownMenuItem>
                    )
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default WorkflowNodeDropdownMenu;

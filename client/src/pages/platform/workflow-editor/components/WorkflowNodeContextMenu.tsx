import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';

import '@/shared/styles/dropdownMenu.css';
import {
    ContextMenu,
    ContextMenuContent,
    ContextMenuItem,
    ContextMenuSeparator,
    ContextMenuShortcut,
    ContextMenuTrigger,
} from '@/components/ui/context-menu';
import {useShowNodeShortcuts} from '@/pages/platform/workflow-editor/hooks/useNodeCommandsActive';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {getWorkflowNodeMenuItems} from '@/pages/platform/workflow-editor/utils/getWorkflowNodeMenuItems';
import {NodeDataType} from '@/shared/types';
import {ReactNode, useEffect, useMemo, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface WorkflowNodeContextMenuProps {
    canPaste?: boolean;
    children: ReactNode;
    data: NodeDataType;
    hasSavedPosition: boolean;
    onCopy?: () => void;
    onCut?: () => void;
    onDelete: () => void;
    onInfo?: () => void;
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
}

const WorkflowNodeContextMenu = ({
    canPaste = false,
    children,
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
    showCopyAction = false,
    showCutAction = false,
    showDeleteAction = false,
    showDisableAction = false,
    showInfoAction = false,
    showRenameAction = false,
    showReplaceAction = false,
}: WorkflowNodeContextMenuProps) => {
    const [menuReady, setMenuReady] = useState(false);

    const menuReadyTimeoutRef = useRef<ReturnType<typeof setTimeout>>(undefined);

    const copiedNode = useWorkflowEditorStore((state) => state.copiedNode);

    const readOnly = useWorkflowEditorReadOnly();

    const showShortcuts = useShowNodeShortcuts(data.workflowNodeName);

    const handleOpenChange = (open: boolean) => {
        clearTimeout(menuReadyTimeoutRef.current);

        setMenuReady(false);

        if (open) {
            menuReadyTimeoutRef.current = setTimeout(() => setMenuReady(true), 200);
        }
    };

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

    useEffect(() => () => clearTimeout(menuReadyTimeoutRef.current), []);

    return (
        <ContextMenu onOpenChange={handleOpenChange}>
            <ContextMenuTrigger asChild>{children}</ContextMenuTrigger>

            <ContextMenuContent
                className={twMerge('w-workflow-node-context-menu-width p-0', !menuReady && 'pointer-events-none')}
                onCloseAutoFocus={(event) => event.preventDefault()}
            >
                {menuItems.map((menuItem) =>
                    menuItem.type === 'separator' ? (
                        <ContextMenuSeparator className="m-0" key={menuItem.key} />
                    ) : (
                        <ContextMenuItem
                            className={twMerge(
                                menuItem.variant === 'destructive'
                                    ? 'dropdown-menu-item-destructive'
                                    : 'dropdown-menu-item',
                                menuItem.key === 'paste' ? 'w-full' : 'gap-2'
                            )}
                            key={menuItem.key}
                            onClick={menuItem.onSelect}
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
                                <ContextMenuShortcut aria-hidden className="shrink-0">
                                    {menuItem.shortcut}
                                </ContextMenuShortcut>
                            )}
                        </ContextMenuItem>
                    )
                )}
            </ContextMenuContent>
        </ContextMenu>
    );
};

export default WorkflowNodeContextMenu;

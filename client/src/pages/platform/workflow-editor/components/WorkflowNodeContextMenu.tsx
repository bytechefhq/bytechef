import '@/shared/styles/dropdownMenu.css';
import {
    ContextMenu,
    ContextMenuContent,
    ContextMenuItem,
    ContextMenuSeparator,
    ContextMenuShortcut,
    ContextMenuTrigger,
} from '@/components/ui/context-menu';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {getWorkflowNodeMenuItems} from '@/pages/platform/workflow-editor/utils/getWorkflowNodeMenuItems';
import {NodeDataType} from '@/shared/types';
import {ReactNode, useEffect, useMemo, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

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

    const {copiedNode, nodeShortcutsEnabled} = useWorkflowEditorStore(
        useShallow((state) => ({
            copiedNode: state.copiedNode,
            nodeShortcutsEnabled: state.nodeShortcutsEnabled,
        }))
    );

    const showShortcuts = nodeShortcutsEnabled && !data.clusterElementType;

    const handleOpenChange = (open: boolean) => {
        clearTimeout(menuReadyTimeoutRef.current);

        setMenuReady(false);

        if (open) {
            menuReadyTimeoutRef.current = setTimeout(() => setMenuReady(true), 200);
        }
    };

    const menuItems = useMemo(
        () =>
            getWorkflowNodeMenuItems({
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
            }),
        [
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
        ]
    );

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

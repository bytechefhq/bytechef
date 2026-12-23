import {toVisibleSource} from '@/pages/automation/apps/byteChefAppSourceText';
import {useEffect} from 'react';

import ToolApprovalBlockedReason, {UNREADABLE_ARGUMENTS} from './ToolApprovalBlockedReason';
import {type ToolApprovalBodyProps} from './toolApprovalBodies';

const ToolApprovalUnreadableArguments = ({args, blockedReasonId, onBlockedChange, resolved}: ToolApprovalBodyProps) => {
    useEffect(() => onBlockedChange(true), [onBlockedChange]);

    return (
        <>
            <section aria-label="Arguments">
                <pre className="max-h-96 overflow-auto rounded-md border p-2 text-xs break-words whitespace-pre-wrap">
                    {toVisibleSource(JSON.stringify(args, null, 4)).text}
                </pre>
            </section>

            {!resolved && <ToolApprovalBlockedReason block={UNREADABLE_ARGUMENTS} id={blockedReasonId} />}
        </>
    );
};

export default ToolApprovalUnreadableArguments;

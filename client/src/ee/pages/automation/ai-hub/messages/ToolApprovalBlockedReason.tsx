import Button from '@/components/Button/Button';

export interface ToolApprovalBlockI {
    pending?: boolean;
    reason: string;
    retry?: () => void;
}

export const CHECKING_PERMISSIONS: ToolApprovalBlockI = {pending: true, reason: 'Checking your permissions.'};

export const MISSING_PERMISSION: ToolApprovalBlockI = {
    reason: 'Only someone who can manage apps in Development can allow this.',
};

export const UNREADABLE_ARGUMENTS: ToolApprovalBlockI = {
    reason: 'The arguments of this call cannot be read, so it cannot be allowed.',
};

const ToolApprovalBlockedReason = ({block, id}: {block: ToolApprovalBlockI; id: string}) => (
    <div className="flex items-center gap-2 text-sm" role={block.pending ? 'status' : 'alert'}>
        <p className={block.pending ? 'text-muted-foreground' : 'text-destructive'} id={id}>
            {block.reason}
        </p>

        {block.retry && <Button label="Retry" onClick={block.retry} size="sm" type="button" variant="outline" />}
    </div>
);

export default ToolApprovalBlockedReason;

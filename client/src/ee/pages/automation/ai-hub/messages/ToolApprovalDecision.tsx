import Button from '@/components/Button/Button';
import {useState} from 'react';

interface ToolApprovalDecisionProps {
    allowBlocked: boolean;
    blockedReasonId: string;
    onDecide: (approved: boolean) => void;
}

const ToolApprovalDecision = ({allowBlocked, blockedReasonId, onDecide}: ToolApprovalDecisionProps) => {
    const [submitted, setSubmitted] = useState(false);

    const handleDecide = (approved: boolean) => {
        if (submitted || (approved && allowBlocked)) {
            return;
        }

        setSubmitted(true);

        onDecide(approved);
    };

    return (
        <div className="flex items-center gap-2 pt-1">
            <Button
                aria-describedby={allowBlocked ? blockedReasonId : undefined}
                disabled={submitted || allowBlocked}
                label="Allow"
                onClick={() => handleDecide(true)}
                size="sm"
            />

            <Button disabled={submitted} label="Deny" onClick={() => handleDecide(false)} size="sm" variant="outline" />
        </div>
    );
};

export default ToolApprovalDecision;

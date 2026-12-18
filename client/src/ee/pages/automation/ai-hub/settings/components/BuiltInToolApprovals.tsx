import Switch from '@/components/Switch/Switch';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';

interface BuiltInToolApprovalsProps {
    disabled: boolean;
    exemptToolNames: string[];
    onApprovalChange: (toolName: string, approvalRequired: boolean) => void;
    toolNames: string[];
}

const BuiltInToolApprovals = ({disabled, exemptToolNames, onApprovalChange, toolNames}: BuiltInToolApprovalsProps) => (
    <div className="rounded-md border">
        <Table>
            <TableHeader>
                <TableRow>
                    <TableHead className="px-4">Tool</TableHead>

                    <TableHead className="w-48 px-4 text-right">Requires approval</TableHead>
                </TableRow>
            </TableHeader>

            <TableBody>
                {toolNames.map((toolName) => (
                    <TableRow key={toolName}>
                        <TableCell className="px-4 font-mono">{toolName}</TableCell>

                        <TableCell className="px-4 text-right">
                            <Switch
                                aria-label={`Require approval for ${toolName}`}
                                checked={!exemptToolNames.includes(toolName)}
                                disabled={disabled}
                                onCheckedChange={(checked) => onApprovalChange(toolName, checked)}
                            />
                        </TableCell>
                    </TableRow>
                ))}
            </TableBody>
        </Table>
    </div>
);

export default BuiltInToolApprovals;

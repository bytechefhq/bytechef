import Button from '@/components/Button/Button';
import {Badge} from '@/components/ui/badge';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import {AiHubToolApprovalRuleMode, type AiHubToolApprovalRulesQuery} from '@/shared/middleware/graphql';
import {Trash2Icon} from 'lucide-react';

export type AiHubToolApprovalRuleType = AiHubToolApprovalRulesQuery['aiHubToolApprovalRules'][number];

interface ToolApprovalRulesProps {
    canManage: boolean;
    disabled: boolean;
    onDeleteRule: (rule: AiHubToolApprovalRuleType) => void;
    rules: AiHubToolApprovalRuleType[];
}

const ToolApprovalRules = ({canManage, disabled, onDeleteRule, rules}: ToolApprovalRulesProps) => (
    <div className="rounded-md border">
        <Table>
            <TableHeader>
                <TableRow>
                    <TableHead className="w-1/2 px-4">Tool</TableHead>

                    <TableHead className="px-4">Approval</TableHead>

                    {canManage && <TableHead className="w-16 px-4" />}
                </TableRow>
            </TableHeader>

            <TableBody>
                {rules.length === 0 && (
                    <TableRow>
                        <TableCell className="px-4 text-content-neutral-secondary" colSpan={canManage ? 3 : 2}>
                            No rules yet. Add one to change the approval of a tool that is not built in, such as a
                            component tool.
                        </TableCell>
                    </TableRow>
                )}

                {rules.map((rule) => (
                    <TableRow key={rule.id}>
                        <TableCell className="px-4 font-mono">{rule.toolName}</TableCell>

                        <TableCell className="px-4">
                            <Badge variant="outline">
                                {rule.mode === AiHubToolApprovalRuleMode.Require ? 'Required' : 'Not required'}
                            </Badge>
                        </TableCell>

                        {canManage && (
                            <TableCell className="px-4 text-right">
                                <Button
                                    aria-label={`Delete the rule for ${rule.toolName}`}
                                    disabled={disabled}
                                    icon={<Trash2Icon className="size-4" />}
                                    onClick={() => onDeleteRule(rule)}
                                    size="iconSm"
                                    variant="ghost"
                                />
                            </TableCell>
                        )}
                    </TableRow>
                ))}
            </TableBody>
        </Table>
    </div>
);

export default ToolApprovalRules;

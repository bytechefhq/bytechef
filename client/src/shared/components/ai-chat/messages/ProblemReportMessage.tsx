import Button from '@/components/Button/Button';
import {Input} from '@/components/ui/input';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {
    ProblemReportI,
    isGitHubIssuesUrl,
    toProblemReportIssue,
} from '@/shared/components/ai-chat/messages/toProblemReportIssue';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {DataMessagePartProps} from '@assistant-ui/react';
import {ExternalLinkIcon} from 'lucide-react';
import {useId, useState} from 'react';
import {toast} from 'sonner';

export interface ProblemReportDataI extends ProblemReportI {
    kind: 'problem-report';
}

type EditableFieldType = 'additionalContext' | 'description' | 'expectedResult' | 'stepsToReproduce';

const EDITABLE_FIELDS: Array<{label: string; name: EditableFieldType}> = [
    {label: 'What happened', name: 'description'},
    {label: 'Steps to reproduce', name: 'stepsToReproduce'},
    {label: 'Expected result', name: 'expectedResult'},
    {label: 'Details', name: 'additionalContext'},
];

const ProblemReportMessage = ({data}: DataMessagePartProps<ProblemReportDataI>) => {
    const [problemReport, setProblemReport] = useState<ProblemReportI>(data);

    const reportBugUrl = useApplicationInfoStore((state) => state.docs.reportBugUrl);

    const fieldIdPrefix = useId();

    const handleFieldChange = (name: EditableFieldType | 'title', value: string) =>
        setProblemReport((currentProblemReport) => ({...currentProblemReport, [name]: value}));

    const handleOpenIssueClick = async () => {
        if (!isGitHubIssuesUrl(reportBugUrl)) {
            return;
        }

        const {textToPaste, url} = toProblemReportIssue(reportBugUrl, problemReport);

        if (textToPaste) {
            try {
                await navigator.clipboard.writeText(textToPaste);

                toast.info('The report is too long for a link, so it was copied. Paste it into the GitHub form.');
            } catch {
                toast.error('The report is too long for a link. Shorten it and try again.');

                return;
            }
        }

        window.open(url, '_blank', 'noopener,noreferrer');
    };

    return (
        <fieldset className="mt-2 flex w-full min-w-0 flex-col gap-3 rounded-md border border-stroke-neutral-secondary p-3">
            <legend className="sr-only">Problem report</legend>

            <div className="flex flex-col gap-1 text-sm">
                <span className="font-medium">Report a problem to ByteChef</span>

                <span className="text-muted-foreground">
                    The GitHub issue will be public. Check that no names, data or keys are left before you open it.
                    Nothing is sent until you submit it on GitHub.
                </span>
            </div>

            <div className="flex flex-col gap-1">
                <Label htmlFor={`${fieldIdPrefix}-title`}>Title</Label>

                <Input
                    id={`${fieldIdPrefix}-title`}
                    onChange={(event) => handleFieldChange('title', event.target.value)}
                    value={problemReport.title}
                />
            </div>

            {EDITABLE_FIELDS.map(({label, name}) => (
                <div className="flex flex-col gap-1" key={name}>
                    <Label htmlFor={`${fieldIdPrefix}-${name}`}>{label}</Label>

                    <Textarea
                        id={`${fieldIdPrefix}-${name}`}
                        onChange={(event) => handleFieldChange(name, event.target.value)}
                        rows={4}
                        value={problemReport[name]}
                    />
                </div>
            ))}

            <span className="text-xs text-muted-foreground">
                Also included: ByteChef {problemReport.version} on {problemReport.operatingSystem}
            </span>

            {isGitHubIssuesUrl(reportBugUrl) && (
                <Button
                    className="self-start"
                    disabled={problemReport.title.trim().length === 0}
                    icon={<ExternalLinkIcon />}
                    label="Open GitHub issue"
                    onClick={handleOpenIssueClick}
                />
            )}
        </fieldset>
    );
};

export default ProblemReportMessage;

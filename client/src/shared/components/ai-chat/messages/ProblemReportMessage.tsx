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
import {copyTextToClipboard} from '@/shared/util/clipboard-utils';
import {DataMessagePartProps} from '@assistant-ui/react';
import {ExternalLinkIcon} from 'lucide-react';
import {useId, useState} from 'react';
import {toast} from 'sonner';

export interface ProblemReportDataI extends ProblemReportI {
    kind: 'problem-report';
}

const MAX_TITLE_LENGTH = 120;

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

    const isTitleMissing = problemReport.title.trim().length === 0;

    const handleFieldChange = (name: EditableFieldType | 'title', value: string) =>
        setProblemReport((currentProblemReport) => ({...currentProblemReport, [name]: value}));

    const handleOpenIssueClick = async () => {
        if (!isGitHubIssuesUrl(reportBugUrl)) {
            return;
        }

        const {textToPaste, url} = toProblemReportIssue(reportBugUrl, problemReport);

        if (!textToPaste) {
            window.open(url, '_blank', 'noopener,noreferrer');

            return;
        }

        const copied = await copyTextToClipboard(textToPaste);

        if (!copied) {
            toast.error(
                'The report is too long for a link and could not be copied. Copy the fields by hand or shorten them.'
            );

            return;
        }

        toast.info('The report is too long for a link, so it was copied.', {
            action: {
                label: 'Open GitHub form',
                onClick: () => window.open(url, '_blank', 'noopener,noreferrer'),
            },
            description: 'Open the form and paste each part into the matching field.',
            duration: Infinity,
        });
    };

    return (
        <fieldset className="mt-2 flex w-full min-w-0 flex-col gap-3 rounded-md border border-stroke-neutral-secondary p-3">
            <legend className="sr-only">Problem report</legend>

            <div className="flex flex-col gap-1 text-sm">
                <span className="font-medium">Report a problem to ByteChef</span>

                <span className="text-muted-foreground">
                    Check that no names, ids, data or keys are left. Opening the form passes this text to GitHub, and
                    the issue becomes public once you submit it there.
                </span>
            </div>

            <div className="flex flex-col gap-1">
                <Label htmlFor={`${fieldIdPrefix}-title`}>Title</Label>

                <Input
                    id={`${fieldIdPrefix}-title`}
                    maxLength={MAX_TITLE_LENGTH}
                    onChange={(event) => handleFieldChange('title', event.target.value)}
                    value={problemReport.title}
                />

                {isTitleMissing && <span className="text-xs text-destructive">Enter a title to continue.</span>}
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
                Also included: ByteChef {problemReport.version}, server on {problemReport.operatingSystem}
            </span>

            {isGitHubIssuesUrl(reportBugUrl) ? (
                <Button
                    className="self-start"
                    disabled={isTitleMissing}
                    icon={<ExternalLinkIcon />}
                    label="Open GitHub issue"
                    onClick={handleOpenIssueClick}
                />
            ) : (
                <span className="text-xs text-muted-foreground">Reporting is not configured on this server.</span>
            )}
        </fieldset>
    );
};

export default ProblemReportMessage;

import type {ApprovalFormInputI} from '@/utils/approval-form';

export interface AskUserQuestionOptionI {
    description: string;
    label: string;
}

export interface AskUserQuestionI {
    header: string;
    multiSelect: boolean;
    options: AskUserQuestionOptionI[];
    question: string;
}

export interface AskUserQuestionEventI {
    questions: AskUserQuestionI[];
    resumeUrl?: string;
}

export interface ApprovalRequestEventI {
    expiresAt?: string;
    formDescription?: string;
    formTitle?: string;
    formUrl?: string;
    inputs?: ApprovalFormInputI[];
    requestKind?: string;
    resumeId: string;
    resumeUrl?: string;
}

export class ApprovalResumeError extends Error {
    readonly notAllowed: boolean;
    readonly userMessage: string | null;

    constructor(status: number, userMessage: string | null, notAllowed = false) {
        super(`Resume request was not accepted (status ${status})`);

        this.name = 'ApprovalResumeError';
        this.notAllowed = notAllowed;
        this.userMessage = userMessage;
    }
}

const DEFAULT_ANSWER_TITLES: Record<string, string> = {FORM: 'Form', QUESTION: 'Question'};
const EVENT_STREAM_CONTENT_TYPE = 'text/event-stream';
const JSON_CONTENT_TYPE = 'application/json';
const NOT_ALLOWED_TITLE = 'Not allowed';
const WEB_ADDRESS_PATTERN = /^https?:\/\//i;

export function formatApprovalRequest(event: ApprovalRequestEventI): string {
    const title = getApprovalTitle(event);
    const description = event.formDescription ? `\n\n${event.formDescription}` : '';
    const expiry = event.expiresAt ? `\n\nExpires ${new Date(event.expiresAt).toLocaleString()}` : '';
    const link = event.formUrl ? `\n\n[${getFormLinkText(event.requestKind)}](${event.formUrl})` : '';

    return `**${title}**${description}${expiry}${link}`;
}

export function formatAskUserQuestion(event: AskUserQuestionEventI): string {
    if (!Array.isArray(event.questions) || event.questions.length === 0) {
        return '';
    }

    return event.questions
        .map((question) => {
            const options = Array.isArray(question.options) ? question.options : [];
            const optionLines = options
                .map((option, index) => `  ${index + 1}. **${option.label}** — ${option.description}`)
                .join('\n');

            const header = question.header ?? '';
            const text = question.question ?? '';
            const headerSegment = header ? `**${header}**: ` : '';

            return optionLines ? `${headerSegment}${text}\n${optionLines}` : `${headerSegment}${text}`;
        })
        .join('\n\n');
}

export function getApprovalResumeUrl(
    event: Pick<ApprovalRequestEventI, 'resumeId' | 'resumeUrl'>,
    webhookUrl: string,
    baseUrl: string = globalThis.location?.href ?? ''
): string | null {
    if (typeof event.resumeUrl === 'string' && event.resumeUrl.trim().length > 0) {
        return event.resumeUrl;
    }

    if (typeof event.resumeId !== 'string' || event.resumeId.trim().length === 0) {
        return null;
    }

    let origin: string;

    try {
        origin = new URL(webhookUrl, baseUrl || undefined).origin;
    } catch {
        return null;
    }

    return `${origin}/job/resume/${encodeURIComponent(event.resumeId)}`;
}

export function getApprovalTitle({formTitle, requestKind}: {formTitle?: string; requestKind?: string}): string {
    return formTitle || (requestKind && DEFAULT_ANSWER_TITLES[requestKind]) || 'Approval requested';
}

export function getFormLinkText(requestKind?: string): string {
    return isAnswerRequest(requestKind) ? 'Open the form' : 'Open the approval form';
}

export function getResolvedMessage(
    request: {formTitle?: string; requestKind?: string},
    payload: Record<string, unknown>
): string {
    const title = getApprovalTitle(request);

    if (isAnswerRequest(request.requestKind)) {
        return `**${title}**: answered.`;
    }

    return `**${title}** — ${payload.approved ? 'approved' : 'discarded'}.`;
}

export function isAnswerRequest(requestKind?: string): boolean {
    return requestKind !== undefined && Object.keys(DEFAULT_ANSWER_TITLES).includes(requestKind);
}

export function getSafeFormUrl(formUrl?: string): string | null {
    return formUrl && WEB_ADDRESS_PATTERN.test(formUrl) ? formUrl : null;
}

export function isEventStreamResponse(response: Response): boolean {
    const contentType = response.headers.get('content-type') ?? '';

    return contentType.includes(EVENT_STREAM_CONTENT_TYPE);
}

export async function toApprovalResumeError(response: Response, answering = false): Promise<ApprovalResumeError> {
    const {status} = response;

    if (status === 400) {
        const problemDetail = (await response.json().catch(() => null)) as {detail?: unknown} | null;

        return new ApprovalResumeError(
            status,
            typeof problemDetail?.detail === 'string' && problemDetail.detail ? problemDetail.detail : null
        );
    }

    if (status === 403) {
        const problemDetail = (await response.json().catch(() => null)) as {title?: unknown} | null;

        if (problemDetail?.title === NOT_ALLOWED_TITLE) {
            return new ApprovalResumeError(
                status,
                "You can't answer this. Ask the person who set it up for access.",
                true
            );
        }

        return new ApprovalResumeError(
            status,
            'This request needs an identified approver. It is still open for an administrator to approve.'
        );
    }

    if (status === 409) {
        return new ApprovalResumeError(status, 'Still preparing — try again in a moment.');
    }

    if (status === 410) {
        return new ApprovalResumeError(
            status,
            answering
                ? 'This request was already answered or has expired.'
                : 'This approval has expired or was already resolved, and can no longer be submitted.'
        );
    }

    if (status === 422) {
        return new ApprovalResumeError(
            status,
            `The workflow failed, so this ${answering ? 'answer' : 'decision'} can no longer be applied.`
        );
    }

    return new ApprovalResumeError(status, null);
}

export function isAcceptedResumeResponse(response: Response): boolean {
    if (response.status === 204) {
        return true;
    }

    if (response.status !== 200) {
        return false;
    }

    const contentType = response.headers.get('content-type') ?? '';

    return contentType.includes(EVENT_STREAM_CONTENT_TYPE) || contentType.includes(JSON_CONTENT_TYPE);
}

const GITHUB_ISSUES_URL_PATTERN = /^https:\/\/github\.com\/[\w.-]+\/[\w.-]+\/issues\/?$/;
const ISSUE_TEMPLATE = 'bug-report.yaml';
const MAX_ENCODED_ISSUE_URL_LENGTH = 6500;

export interface ProblemReportI {
    additionalContext: string;
    description: string;
    expectedResult: string;
    operatingSystem: string;
    stepsToReproduce: string;
    title: string;
    version: string;
}

export const isGitHubIssuesUrl = (url: string | undefined): url is string =>
    url !== undefined && GITHUB_ISSUES_URL_PATTERN.test(url);

const toIssueUrl = (reportBugUrl: string, parameters: Record<string, string>) =>
    `${reportBugUrl.replace(/\/$/, '')}/new?${new URLSearchParams({template: ISSUE_TEMPLATE, ...parameters})}`;

const toReportText = ({additionalContext, description, expectedResult, stepsToReproduce}: ProblemReportI) =>
    [
        `Describe the bug\n${description}`,
        `Steps To Reproduce\n${stepsToReproduce}`,
        `Expected behavior\n${expectedResult}`,
        `Additional context\n${additionalContext}`,
    ].join('\n\n');

export const toProblemReportIssue = (
    reportBugUrl: string,
    problemReport: ProblemReportI
): {textToPaste?: string; url: string} => {
    const requiredParameters = {
        os: problemReport.operatingSystem,
        title: `[bug]: ${problemReport.title}`,
        version: problemReport.version,
    };

    const url = toIssueUrl(reportBugUrl, {
        ...requiredParameters,
        context: problemReport.additionalContext,
        description: problemReport.description,
        expected: problemReport.expectedResult,
        steps: problemReport.stepsToReproduce,
    });

    if (encodeURIComponent(url).length <= MAX_ENCODED_ISSUE_URL_LENGTH) {
        return {url};
    }

    return {textToPaste: toReportText(problemReport), url: toIssueUrl(reportBugUrl, requiredParameters)};
};

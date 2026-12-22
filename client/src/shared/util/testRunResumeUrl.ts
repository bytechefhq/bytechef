const TEST_RUN_RESUME_URL_PATTERN = /^[^?#]*\/internal\/(?:ai-agent-tests|workflow-tests)\/[^/?#]+\/resume(?:[?#]|$)/;

export function isTestRunResumeUrl(url: string): boolean {
    return TEST_RUN_RESUME_URL_PATTERN.test(url);
}

const TEST_RUN_STOP_URL_PATTERN = /^[^?#]*\/internal\/(?:ai-agent-tests|workflow-tests)\/[^/?#]+\/stop(?:[?#]|$)/;

export function isTestRunStopUrl(url: string): boolean {
    return TEST_RUN_STOP_URL_PATTERN.test(url);
}

type AnswerHeadersType = Record<string, string>;

export class FakeUploadRequest extends EventTarget {
    static requests: FakeUploadRequest[] = [];

    body: unknown;
    headers: Record<string, string> = {};
    isAborted = false;
    method = '';
    responseText = '';
    status = 0;
    timeout = 0;
    upload = new EventTarget();
    url = '';

    private answerHeaders: AnswerHeadersType = {};
    private timeoutId: ReturnType<typeof setTimeout> | undefined;

    abort() {
        this.isAborted = true;

        this.end('abort');
    }

    answer(status: number, body: unknown = '', answerHeaders: AnswerHeadersType = {}) {
        this.answerHeaders = answerHeaders;
        this.responseText = typeof body === 'string' ? body : JSON.stringify(body);
        this.status = status;

        this.end('load');
    }

    breakOff() {
        this.end('error');
    }

    getResponseHeader(name: string) {
        return this.answerHeaders[name] ?? null;
    }

    open(method: string, url: string) {
        this.method = method;
        this.url = url;
    }

    progress(loaded: number, total: number) {
        this.upload.dispatchEvent(new ProgressEvent('progress', {lengthComputable: true, loaded, total}));
    }

    send(body: unknown) {
        this.body = body;

        FakeUploadRequest.requests.push(this);

        if (this.timeout) {
            this.timeoutId = setTimeout(() => this.end('timeout'), this.timeout);
        }
    }

    setRequestHeader(name: string, value: string) {
        this.headers[name] = value;
    }

    private end(type: string) {
        clearTimeout(this.timeoutId);

        this.dispatchEvent(new ProgressEvent(type));
    }
}

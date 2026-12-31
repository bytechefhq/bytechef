export class FakeEventSource extends EventTarget {
    static instances: FakeEventSource[] = [];

    isClosed = false;
    onerror: ((event: Event) => void) | null = null;

    private readonly abortController = new AbortController();

    constructor(readonly url: string) {
        super();

        FakeEventSource.instances.push(this);

        void this.read();
    }

    static get open(): FakeEventSource[] {
        return FakeEventSource.instances.filter(({isClosed}) => !isClosed);
    }

    close(): void {
        this.isClosed = true;

        this.abortController.abort();
    }

    private fail(): void {
        if (!this.isClosed) {
            this.onerror?.(new Event('error'));
        }
    }

    private async read(): Promise<void> {
        try {
            const response = await fetch(this.url, {
                headers: {accept: 'text/event-stream'},
                signal: this.abortController.signal,
            });

            if (!response.ok || response.headers.get('content-type') !== 'text/event-stream') {
                this.fail();

                return;
            }

            const decoder = new TextDecoder();
            const reader = response.body!.getReader();
            let text = '';

            for (let result = await reader.read(); !result.done; result = await reader.read()) {
                const parts = (text + decoder.decode(result.value, {stream: true})).split('\n\n');

                text = parts.pop()!;

                parts.forEach((part) => this.receive(part));
            }
        } catch {
            this.fail();

            return;
        }

        this.fail();
    }

    private receive(part: string): void {
        const fields = new Map(
            part.split('\n').map((line) => {
                const index = line.indexOf(':');

                return [line.slice(0, index), line.slice(index + 1)] as const;
            })
        );

        if (!this.isClosed) {
            this.dispatchEvent(new MessageEvent(fields.get('event')!, {data: fields.get('data')}));
        }
    }
}

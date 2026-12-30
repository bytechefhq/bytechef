export class FakeEventSource extends EventTarget {
    static instances: FakeEventSource[] = [];

    static get last() {
        return FakeEventSource.instances.at(-1)!;
    }

    isClosed = false;
    onerror: ((event: Event) => void) | null = null;

    constructor(readonly url: string) {
        super();

        FakeEventSource.instances.push(this);
    }

    close() {
        this.isClosed = true;
    }

    emit(name: string, data: unknown) {
        if (!this.isClosed) {
            this.dispatchEvent(new MessageEvent(name, {data: JSON.stringify(data)}));
        }
    }

    fail() {
        if (!this.isClosed) {
            this.onerror?.(new Event('error'));
        }
    }
}

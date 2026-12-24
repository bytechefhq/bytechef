import {vi} from 'vitest';

const {createElementNS} = Document.prototype;

export function installTestResizeObserver(startWidth = 0) {
    const observers = new Set<TestResizeObserver>();
    const widths = new Map<Element, number>();

    let defaultWidth = startWidth;
    let drawingCount = 0;

    class TestResizeObserver {
        readonly targets = new Set<Element>();

        constructor(readonly callback: () => void) {
            observers.add(this);
        }

        disconnect() {
            this.targets.clear();
        }

        observe(target: Element) {
            this.targets.add(target);
        }

        unobserve(target: Element) {
            this.targets.delete(target);
        }
    }

    vi.stubGlobal('ResizeObserver', TestResizeObserver);

    vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function (this: Element) {
        return new DOMRect(0, 0, this.isConnected ? (widths.get(this) ?? defaultWidth) : 0, 0);
    });

    Document.prototype.createElementNS = function (this: Document, namespace: string | null, name: string) {
        drawingCount += name === 'svg' ? 1 : 0;

        return createElementNS.call(this, namespace, name);
    } as typeof createElementNS;

    return {
        countDrawings: () => drawingCount,
        countObserved: () => [...observers].reduce((sum, {targets}) => sum + targets.size, 0),
        setAllWidths: (width: number) => {
            defaultWidth = width;

            widths.clear();

            observers.forEach(({callback, targets}) => targets.size > 0 && callback());
        },
        setWidth: (element: Element, width: number) => {
            widths.set(element, width);

            observers.forEach(({callback, targets}) => targets.has(element) && callback());
        },
    };
}

import {vi} from 'vitest';

const {createElementNS} = Document.prototype;

export function installTestResizeObserver(startWidth = 0) {
    const observers = new Set<TestResizeObserver>();
    const widths = new Map<Element, number>();

    let defaultWidth = startWidth;
    let drawingCount = 0;

    class TestResizeObserver {
        readonly targets = new Map<Element, number | undefined>();

        constructor(readonly callback: () => void) {
            observers.add(this);
        }

        disconnect() {
            this.targets.clear();
        }

        observe(target: Element) {
            if (!this.targets.has(target)) {
                this.targets.set(target, undefined);
            }
        }

        unobserve(target: Element) {
            this.targets.delete(target);
        }
    }

    const readWidth = (target: Element) => (target.isConnected ? (widths.get(target) ?? defaultWidth) : 0);

    const showFrame = () => {
        let reportCount = 0;

        for (const {callback, targets} of observers) {
            const changedTargets = [...targets].filter(([target, width]) => readWidth(target) !== width);

            changedTargets.forEach(([target]) => targets.set(target, readWidth(target)));

            if (changedTargets.length > 0) {
                reportCount++;

                callback();
            }
        }

        return reportCount;
    };

    vi.stubGlobal('ResizeObserver', TestResizeObserver);

    vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function (this: Element) {
        return new DOMRect(0, 0, readWidth(this), 0);
    });

    Document.prototype.createElementNS = function (this: Document, namespace: string | null, name: string) {
        drawingCount += name === 'svg' ? 1 : 0;

        return createElementNS.call(this, namespace, name);
    } as typeof createElementNS;

    return {
        changeWidth: (element: Element, width: number) => {
            widths.set(element, width);
        },
        countDrawings: () => drawingCount,
        countObserved: () => [...observers].reduce((sum, {targets}) => sum + targets.size, 0),
        setAllWidths: (width: number) => {
            defaultWidth = width;

            widths.clear();

            showFrame();
        },
        setWidth: (element: Element, width: number) => {
            widths.set(element, width);

            showFrame();
        },
        showFrame,
    };
}

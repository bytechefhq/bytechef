const {apply, construct, get, getOwnPropertyDescriptor} = Reflect;

const FIELD_PROTOTYPES: Record<string, () => object> = {
    button: () => HTMLButtonElement.prototype,
    input: () => HTMLInputElement.prototype,
    select: () => HTMLSelectElement.prototype,
    textarea: () => HTMLTextAreaElement.prototype,
};

const TEXT_FIELD_TAGS = ['input', 'textarea'];

export function captureDomFunctions() {
    const createBitmap = globalThis.createImageBitmap;
    const Observer = ResizeObserver;
    const ViewObserver = IntersectionObserver;

    const fieldSelections = new Map(
        TEXT_FIELD_TAGS.map((tag) => {
            const prototype = FIELD_PROTOTYPES[tag]();

            return [
                tag,
                {
                    end: captureProperty<number | null>(prototype, 'selectionEnd'),
                    start: captureProperty<number | null>(prototype, 'selectionStart'),
                },
            ];
        })
    );

    const fieldValues = new Map(
        Object.entries(FIELD_PROTOTYPES).map(([tag, getPrototype]) => [
            tag,
            captureProperty<string>(getPrototype(), 'value'),
        ])
    );

    return {
        addEventListener: captureMethod<
            [type: string, listener: (event: Event) => void, options?: AddEventListenerOptions]
        >(EventTarget.prototype, 'addEventListener'),
        canvasHeight: captureProperty<number>(HTMLCanvasElement.prototype, 'height'),
        canvasWidth: captureProperty<number>(HTMLCanvasElement.prototype, 'width'),
        checked: captureProperty<boolean>(HTMLInputElement.prototype, 'checked'),
        closeBitmap: captureMethod<[]>(ImageBitmap.prototype, 'close'),
        createBitmap: (picture: Blob, options: ImageBitmapOptions) =>
            apply(createBitmap, undefined, [picture, options]) as Promise<ImageBitmap>,
        createElement: captureMethod<[tag: string], HTMLElement>(Document.prototype, 'createElement'),
        createElementNS: captureMethod<[namespace: string, name: string], SVGElement>(
            Document.prototype,
            'createElementNS'
        ),
        createResizeObserver: (callback: () => void) => construct(Observer, [callback]) as ResizeObserver,
        createTextNode: captureMethod<[text: string], Text>(Document.prototype, 'createTextNode'),
        createViewObserver: (
            callback: (entries: IntersectionObserverEntry[]) => void,
            options: IntersectionObserverInit
        ) => construct(ViewObserver, [callback, options]) as IntersectionObserver,
        drawImage: captureMethod<[picture: ImageBitmap, x: number, y: number, width: number, height: number]>(
            CanvasRenderingContext2D.prototype,
            'drawImage'
        ),
        elementFromPoint: captureMethod<[x: number, y: number], Element | null>(Document.prototype, 'elementFromPoint'),
        fieldSelections,
        fieldValues,
        files: captureProperty<FileList | null>(HTMLInputElement.prototype, 'files'),
        firstChild: captureProperty<Node | null>(Node.prototype, 'firstChild'),
        focus: captureMethod<[options: FocusOptions]>(HTMLElement.prototype, 'focus'),
        getBoundingClientRect: captureMethod<[], DOMRect>(Element.prototype, 'getBoundingClientRect'),
        getContext: captureMethod<[type: '2d'], CanvasRenderingContext2D | null>(
            HTMLCanvasElement.prototype,
            'getContext'
        ),
        hasFocus: captureMethod<[], boolean>(Document.prototype, 'hasFocus'),
        insertBefore: captureMethod<[child: Node, nextChild: Node | null]>(Node.prototype, 'insertBefore'),
        isConnected: captureProperty<boolean>(Node.prototype, 'isConnected'),
        matches: captureMethod<[selector: string], boolean>(Element.prototype, 'matches'),
        nextSibling: captureProperty<Node | null>(Node.prototype, 'nextSibling'),
        observe: captureMethod<[target: Element]>(Observer.prototype, 'observe'),
        observeView: captureMethod<[target: Element]>(ViewObserver.prototype, 'observe'),
        optionSelected: captureProperty<boolean>(HTMLOptionElement.prototype, 'selected'),
        optionValue: captureProperty<string>(HTMLOptionElement.prototype, 'value'),
        pageElement: document.documentElement,
        parentNode: captureProperty<Node | null>(Node.prototype, 'parentNode'),
        querySelectorAll: captureMethod<[selector: string], NodeListOf<Element>>(Element.prototype, 'querySelectorAll'),
        removeAttribute: captureMethod<[name: string]>(Element.prototype, 'removeAttribute'),
        removeChild: captureMethod<[child: Node]>(Node.prototype, 'removeChild'),
        reportValidity: captureMethod<[], boolean>(HTMLFormElement.prototype, 'reportValidity'),
        scrollLeft: captureProperty<number>(Element.prototype, 'scrollLeft'),
        scrollTop: captureProperty<number>(Element.prototype, 'scrollTop'),
        setAttribute: captureMethod<[name: string, value: string]>(Element.prototype, 'setAttribute'),
        setCustomValidity: captureMethod<[message: string]>(HTMLInputElement.prototype, 'setCustomValidity'),
        setProperty: captureMethod<[name: string, value: string]>(CSSStyleDeclaration.prototype, 'setProperty'),
        style: captureProperty<CSSStyleDeclaration>(HTMLElement.prototype, 'style'),
        textData: captureProperty<string>(CharacterData.prototype, 'data'),
        unobserve: captureMethod<[target: Element]>(Observer.prototype, 'unobserve'),
        unobserveView: captureMethod<[target: Element]>(ViewObserver.prototype, 'unobserve'),
    };
}

export type DomFunctionsType = ReturnType<typeof captureDomFunctions>;

function captureMethod<ArgumentsType extends unknown[], ResultType = void>(prototype: object, name: string) {
    const method = get(prototype, name) as () => unknown;

    return (target: object, ...methodArguments: ArgumentsType) => apply(method, target, methodArguments) as ResultType;
}

function captureProperty<ValueType>(prototype: object, name: string) {
    const descriptor = getOwnPropertyDescriptor(prototype, name);

    return {
        read: (target: object) => apply(descriptor!.get!, target, []) as ValueType,
        write: (target: object, value: ValueType) => {
            apply(descriptor!.set!, target, [value]);
        },
    };
}

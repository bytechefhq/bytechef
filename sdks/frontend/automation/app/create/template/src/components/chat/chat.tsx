import {MessageCircleIcon} from 'lucide-react';
import {
    type CSSProperties,
    lazy,
    type KeyboardEvent,
    type PointerEvent,
    type ReactNode,
    Suspense,
    useEffect,
    useRef,
    useState,
} from 'react';

import {Button} from '@/components/ui/button';

import {ChatBoundary} from './chat-boundary';
import {onOpenChat, toShortLine} from './open-chat';

export interface ChatProps {
    agent: string;
    children?: ReactNode;
    onAnswered?: () => void;
    side?: 'full' | 'left' | 'right';
    suggestions?: string[];
    width?: number;
}

export interface CountedOpening {
    count: number;
    draft?: string;
}

const DEFAULT_WIDTH = 40;
const MAX_SUGGESTIONS = 4;
const MAX_WIDTH = 75;
const MIN_WIDTH = 25;
const WIDE_SCREEN = '(min-width: 48rem)';
const WIDTH_STEP = 2;

const ChatPane = lazy(() => import('./chat-pane'));

export function Chat(props: ChatProps) {
    return <ChatBeside {...props} key={props.agent} />;
}

function ChatBeside({agent, children, onAnswered, side = 'left', suggestions = [], width = DEFAULT_WIDTH}: ChatProps) {
    const [hasNewAnswer, setHasNewAnswer] = useState(false);
    const [isOpen, setIsOpen] = useState(false);
    const [isWide, setIsWide] = useState<boolean>();
    const [opening, setOpening] = useState<CountedOpening>();
    const [shownWidth, setShownWidth] = useState(() => limitWidth(width));
    const [top, setTop] = useState(0);
    const [wasOpened, setWasOpened] = useState(false);

    const containerRef = useRef<HTMLDivElement>(null);
    const openButtonRef = useRef<HTMLButtonElement>(null);
    const shouldFocusButtonRef = useRef(false);

    const shownSuggestions = [...new Set(suggestions.map(toShortLine))].slice(0, MAX_SUGGESTIONS);

    const isMounted = isWide !== undefined;
    const isCovering = side === 'full' || isWide === false;
    const isPageCovered = isOpen && isCovering;

    const open = () => {
        setHasNewAnswer(false);
        setIsOpen(true);
        setOpening((lastOpening) => ({count: (lastOpening?.count ?? 0) + 1}));
        setWasOpened(true);
    };

    const close = () => {
        shouldFocusButtonRef.current = true;

        setIsOpen(false);
    };

    const handleAnswered = () => {
        if (!isOpen) {
            setHasNewAnswer(true);
        }

        onAnswered?.();
    };

    const changeWidth = (newWidth: number) => {
        const limitedWidth = limitWidth(newWidth);

        setShownWidth(limitedWidth);

        return limitedWidth;
    };

    const handleKeyDown = (event: KeyboardEvent) => {
        const direction = {ArrowLeft: -1, ArrowRight: 1}[event.key];

        if (direction) {
            event.preventDefault();

            storeWidth(agent, changeWidth(shownWidth + direction * WIDTH_STEP * (side === 'left' ? 1 : -1)));
        }
    };

    const handlePointerMove = ({clientX, currentTarget, pointerId}: PointerEvent) => {
        const container = containerRef.current?.getBoundingClientRect();

        if (container && currentTarget.hasPointerCapture(pointerId)) {
            const distance = side === 'left' ? clientX - container.left : container.right - clientX;

            changeWidth((distance / container.width) * 100);
        }
    };

    useEffect(() => {
        const wideScreen = window.matchMedia(WIDE_SCREEN);

        const measure = () =>
            setTop(Math.max(0, (containerRef.current?.getBoundingClientRect().top ?? 0) + window.scrollY));
        const readScreen = () => setIsWide(wideScreen.matches);

        const storedWidth = readWidth(agent);

        if (storedWidth !== undefined) {
            setShownWidth(storedWidth);
        }

        measure();
        readScreen();
        setIsOpen(wideScreen.matches);
        setWasOpened(wideScreen.matches);

        const bodySize = new ResizeObserver(measure);

        bodySize.observe(document.body);

        window.addEventListener('resize', measure);
        wideScreen.addEventListener('change', readScreen);

        return () => {
            bodySize.disconnect();
            window.removeEventListener('resize', measure);
            wideScreen.removeEventListener('change', readScreen);
        };
    }, [agent]);

    useEffect(
        () =>
            onOpenChat(({draft}) => {
                setHasNewAnswer(false);
                setIsOpen(true);
                setOpening((lastOpening) => ({count: (lastOpening?.count ?? 0) + 1, draft}));
                setWasOpened(true);
            }),
        []
    );

    useEffect(() => {
        if (!isOpen && shouldFocusButtonRef.current) {
            shouldFocusButtonRef.current = false;

            openButtonRef.current?.focus();
        }
    }, [isOpen]);

    useEffect(() => {
        if (!isPageCovered || isWide) {
            return;
        }

        const {overflow} = document.body.style;

        document.body.style.overflow = 'hidden';

        return () => {
            document.body.style.overflow = overflow;
        };
    }, [isPageCovered, isWide]);

    const pane = isMounted && wasOpened && (
        <div
            className={
                isCovering
                    ? `${isWide ? 'absolute' : 'fixed'} inset-0 z-40 bg-background`
                    : `relative shrink-0 bg-background ${side === 'left' ? 'order-first border-r' : 'border-l'}`
            }
            hidden={!isOpen}
            style={isCovering ? undefined : {width: `${shownWidth}%`}}
        >
            <ChatBoundary>
                <Suspense fallback={<p className="p-4 text-sm text-muted-foreground">The chat is loading.</p>}>
                    <ChatPane
                        agent={agent}
                        isShown={isOpen}
                        onAnswered={handleAnswered}
                        onClose={close}
                        opening={opening}
                        suggestions={shownSuggestions}
                    />
                </Suspense>
            </ChatBoundary>

            {!isCovering && (
                <div
                    aria-label="Width of the chat"
                    aria-orientation="vertical"
                    aria-valuemax={MAX_WIDTH}
                    aria-valuemin={MIN_WIDTH}
                    aria-valuenow={Math.round(shownWidth)}
                    className={`absolute inset-y-0 z-10 w-2 cursor-col-resize touch-none outline-none hover:bg-ring/50 focus-visible:bg-ring ${side === 'left' ? '-right-1' : '-left-1'}`}
                    onKeyDown={handleKeyDown}
                    onLostPointerCapture={() => storeWidth(agent, shownWidth)}
                    onPointerDown={({currentTarget, pointerId}) => currentTarget.setPointerCapture(pointerId)}
                    onPointerMove={handlePointerMove}
                    role="separator"
                    tabIndex={0}
                />
            )}
        </div>
    );

    return (
        <div
            className="relative flex md:h-[calc(100dvh-var(--chat-top))]"
            ref={containerRef}
            style={{'--chat-top': `${top}px`} as CSSProperties}
        >
            <div className="min-w-0 flex-1 md:overflow-y-auto" inert={isPageCovered}>
                {children}
            </div>

            {pane}

            {isMounted && !isOpen && (
                <Button
                    aria-label={hasNewAnswer ? 'Chat, an answer is finished' : undefined}
                    className={`fixed bottom-4 z-30 shadow-md ${side === 'right' ? 'right-4' : 'left-4'}`}
                    onClick={open}
                    ref={openButtonRef}
                    type="button"
                >
                    <MessageCircleIcon aria-hidden />
                    Chat
                    {hasNewAnswer && <span className="size-2 rounded-full bg-current" />}
                </Button>
            )}
        </div>
    );
}

function getStorageKey(agent: string) {
    return `bytechef-chat-width:${agent}`;
}

function limitWidth(width: number) {
    return Math.min(MAX_WIDTH, Math.max(MIN_WIDTH, width));
}

function readWidth(agent: string) {
    try {
        const storedWidth = Number.parseFloat(window.localStorage.getItem(getStorageKey(agent)) ?? '');

        return Number.isFinite(storedWidth) ? limitWidth(storedWidth) : undefined;
    } catch {
        return undefined;
    }
}

function storeWidth(agent: string, width: number) {
    try {
        window.localStorage.setItem(getStorageKey(agent), width.toFixed(1));
    } catch {
        return;
    }
}

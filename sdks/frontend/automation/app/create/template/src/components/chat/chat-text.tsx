import {MarkdownTextPrimitive} from '@assistant-ui/react-markdown';
import type {ComponentProps, ReactNode} from 'react';
import remarkGfm from 'remark-gfm';

const LINK_PROTOCOLS = ['http:', 'https:', 'mailto:'];
const MAX_ADDRESS_LENGTH = 2000;

const TEXT_CLASS_NAME =
    'flex flex-col gap-3 text-sm leading-relaxed break-words ' +
    '[&_blockquote]:border-l-2 [&_blockquote]:pl-3 ' +
    '[&_code]:rounded [&_code]:bg-muted [&_code]:px-1 [&_code]:py-0.5 [&_code]:text-xs ' +
    '[&_h1]:text-lg [&_h1]:font-semibold [&_h2]:text-base [&_h2]:font-semibold [&_h3]:font-semibold ' +
    '[&_h4]:font-semibold [&_h5]:font-semibold [&_h6]:font-semibold ' +
    '[&_li>p]:inline [&_ol]:list-decimal [&_ol]:pl-5 [&_ul]:list-disc [&_ul]:pl-5 ' +
    '[&_pre]:overflow-x-auto [&_pre]:rounded-md [&_pre]:bg-muted [&_pre]:p-3 [&_pre_code]:p-0';

const COMPONENTS: ComponentProps<typeof MarkdownTextPrimitive>['components'] = {
    a: ({children, href}) => <ChatLink address={href}>{children}</ChatLink>,
    img: ({alt, src}) => <ChatLink address={src}>{alt || 'Picture'}</ChatLink>,
    table: ({children}) => (
        <div className="overflow-x-auto">
            <table className="border-collapse text-left">{children}</table>
        </div>
    ),
    td: ({children}) => <td className="border px-2 py-1">{children}</td>,
    th: ({children}) => <th className="border px-2 py-1 font-semibold">{children}</th>,
};

const REMARK_PLUGINS = [remarkGfm];

export function ChatText() {
    return (
        <MarkdownTextPrimitive
            className={TEXT_CLASS_NAME}
            components={COMPONENTS}
            defer
            remarkPlugins={REMARK_PLUGINS}
            smooth={false}
            urlTransform={(address) => address}
        />
    );
}

function ChatLink({address, children}: {address: unknown; children: ReactNode}) {
    const linkAddress = toLinkAddress(address);

    if (!linkAddress) {
        return <>{children}</>;
    }

    return (
        <a
            className="underline underline-offset-4"
            href={linkAddress}
            referrerPolicy="no-referrer"
            rel="noopener noreferrer"
            target="_blank"
            title={linkAddress}
        >
            {children}
        </a>
    );
}

function toLinkAddress(address: unknown) {
    if (typeof address !== 'string' || address.length > MAX_ADDRESS_LENGTH) {
        return undefined;
    }

    try {
        const {href, password, protocol, username} = new URL(address);

        return LINK_PROTOCOLS.includes(protocol) && !password && !username ? href : undefined;
    } catch {
        return undefined;
    }
}

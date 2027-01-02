import {ACCEPTED_FILES, formatFileSize, getEndText, useAgentChat} from '@bytechef/app/chat';
import {createFileRoute} from '@tanstack/react-router';
import {type FormEvent, useState} from 'react';

export const Route = createFileRoute('/chat')({component: Chat});

function Chat() {
    const {
        addFiles,
        agent,
        conversationId,
        conversations,
        deleteConversation,
        downloadFile,
        error,
        fileError,
        files,
        isConnecting,
        isLoading,
        isWorking,
        listError,
        loadConversations,
        messages,
        needsSignIn,
        newChat,
        openConversation,
        reload,
        removeFile,
        send,
        stop,
    } = useAgentChat('support');
    const [text, setText] = useState('');

    const submit = async (event: FormEvent) => {
        event.preventDefault();

        if (await send(text)) {
            setText('');
        }
    };

    return (
        <main>
            <h1>{agent?.label ?? 'Chat'}</h1>
            <p id="state">{isLoading ? 'loading' : isConnecting ? 'connecting' : isWorking ? 'working' : 'ready'}</p>
            <ol id="messages">
                {messages.map((message) => (
                    <li data-role={message.role} data-state={message.state} key={message.id}>
                        <pre>{message.text}</pre>
                        <small>{getEndText(message)}</small>
                        {message.files?.map((file) => (
                            <button key={file.id} onClick={() => downloadFile(file)} type="button">
                                {file.name}
                            </button>
                        ))}
                    </li>
                ))}
            </ol>
            <p id="error" role="alert">
                {error}
            </p>
            {needsSignIn && (
                <a href="/auth/login?returnTo=%2Fchat" id="sign-in">
                    Sign in
                </a>
            )}
            <form onSubmit={submit}>
                <textarea aria-label="Message" onChange={({target}) => setText(target.value)} value={text} />
                <input
                    accept={ACCEPTED_FILES}
                    aria-label="Files"
                    multiple
                    onChange={({target}) => {
                        addFiles([...(target.files ?? [])]);

                        target.value = '';
                    }}
                    type="file"
                />
                <ul id="files">
                    {files.map(({error: problem, key, name, percent, size, storedFile}) => (
                        <li data-ready={storedFile !== undefined && !problem} key={key}>
                            {name} {problem ?? (storedFile ? formatFileSize(size) : `${percent} %`)}
                            <button aria-label={`Remove ${name}`} onClick={() => removeFile(key)} type="button">
                                Remove
                            </button>
                        </li>
                    ))}
                </ul>
                <p id="file-error">{fileError}</p>
                <button type="submit">Send</button>
                <button disabled={!isWorking} onClick={stop} type="button">
                    Stop
                </button>
                <button onClick={newChat} type="button">
                    New chat
                </button>
                <button onClick={reload} type="button">
                    Load again
                </button>
                <button onClick={loadConversations} type="button">
                    Earlier chats
                </button>
            </form>
            <ul id="conversations">
                {conversations?.map(({id, title}) => (
                    <li key={id}>
                        <button onClick={() => openConversation(id)} type="button">
                            {id === conversationId ? `${title} (open)` : title}
                        </button>
                        <button aria-label={`Delete ${title}`} onClick={() => deleteConversation(id)} type="button">
                            Delete
                        </button>
                    </li>
                ))}
            </ul>
            <p id="list-error">{listError}</p>
            <form action="/auth/logout" method="post">
                <button id="sign-out" type="submit">
                    Sign out
                </button>
            </form>
        </main>
    );
}

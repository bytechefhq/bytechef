/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationRequestDTO;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppChatLiveAnswer {

    private static final String PAUSE = "\n\n";
    private static final Duration WORKING_INTERVAL = Duration.ofSeconds(15);

    private final long answerId;
    private final AppChatFileAddressFilter appChatFileAddressFilter = new AppChatFileAddressFilter();
    private final Object lock = new Object();
    private final int maxLength;
    private final Instant openedDate;
    private final Lock saveLock = new ReentrantLock();
    private final List<Subscription> subscriptions = new ArrayList<>();
    private final String tenantId;
    private final StringBuilder text;
    private final CompletableFuture<Void> textStored = new CompletableFuture<>();

    private boolean changed;
    private boolean closed;
    private @Nullable AppConversationMessageDTO end;
    private boolean held;
    private Instant lastSaveDate;
    private boolean paused;
    private Set<RequestKey> requestKeys = Set.of();
    private List<AppConversationRequestDTO> requests = List.of();
    private boolean tooLong;

    AppChatLiveAnswer(
        String tenantId, long answerId, String text, boolean held, int maxLength, Instant openedDate) {

        this.answerId = answerId;
        this.held = held;
        this.lastSaveDate = openedDate;
        this.maxLength = maxLength;
        this.openedDate = openedDate;
        this.tenantId = tenantId;
        this.text = new StringBuilder(text);
    }

    boolean append(String newText) {
        synchronized (lock) {
            if (closed || tooLong) {
                return false;
            }

            return appendFiltered(appChatFileAddressFilter.accept(newText));
        }
    }

    boolean appendRest() {
        synchronized (lock) {
            if (closed || tooLong) {
                return false;
            }

            return appendFiltered(appChatFileAddressFilter.finish());
        }
    }

    void appendPause() {
        synchronized (lock) {
            if (closed || tooLong || StringUtils.isBlank(text) || text.length() + PAUSE.length() > maxLength ||
                text.toString()
                    .endsWith(PAUSE)) {

                return;
            }

            text.append(PAUSE);

            changed = true;
        }
    }

    void close(@Nullable AppConversationMessageDTO end) {
        synchronized (lock) {
            if (closed) {
                return;
            }

            this.closed = true;
            this.end = end;
        }

        textStored.complete(null);
    }

    boolean closeUnused() {
        synchronized (lock) {
            if (!held && subscriptions.isEmpty()) {
                closed = true;
            }

            return closed;
        }
    }

    long getAnswerId() {
        return answerId;
    }

    Instant getOpenedDate() {
        return openedDate;
    }

    Lock getSaveLock() {
        return saveLock;
    }

    String getTenantId() {
        return tenantId;
    }

    String getText() {
        synchronized (lock) {
            return text.toString();
        }
    }

    CompletableFuture<Void> getTextStored() {
        return textStored;
    }

    boolean hasRequests(List<AppConversationRequest> appConversationRequests) {
        Set<RequestKey> newRequestKeys = getRequestKeys(appConversationRequests);

        synchronized (lock) {
            return newRequestKeys.equals(requestKeys);
        }
    }

    boolean hold() {
        synchronized (lock) {
            if (closed) {
                return false;
            }

            held = true;

            return true;
        }
    }

    boolean isClosed(Subscription subscription) {
        synchronized (lock) {
            return subscription.closed;
        }
    }

    boolean isHeld() {
        synchronized (lock) {
            return held;
        }
    }

    boolean isPaused() {
        synchronized (lock) {
            return paused;
        }
    }

    boolean isSaveDue(Instant now, Duration heartbeatInterval) {
        synchronized (lock) {
            return changed || !now.isBefore(lastSaveDate.plus(heartbeatInterval));
        }
    }

    void letGo() {
        synchronized (lock) {
            held = false;
        }
    }

    void markPaused() {
        synchronized (lock) {
            paused = true;
        }
    }

    void markChanged() {
        synchronized (lock) {
            changed = true;
        }
    }

    void markWorkingDue(Instant now) {
        synchronized (lock) {
            for (Subscription subscription : subscriptions) {
                if (!now.isBefore(subscription.lastWorkingDate.plus(WORKING_INTERVAL))) {
                    subscription.lastWorkingDate = now;
                    subscription.workingDue = true;
                }
            }
        }
    }

    @Nullable
    Consumer<AppChatListener> nextDelivery(Subscription subscription) {
        synchronized (lock) {
            if (subscription.closed) {
                return null;
            }

            int length = text.length();

            if (subscription.position < 0) {
                AppConversationMessageDTO snapshot = subscription.toMessage(text.toString(), requests);

                subscription.position = length;

                return appChatListener -> appChatListener.onSnapshot(snapshot);
            }

            if (closed) {
                AppConversationMessageDTO currentEnd = end;

                subscription.closed = true;

                return currentEnd == null
                    ? AppChatListener::onClose : appChatListener -> appChatListener.onEnd(currentEnd);
            }

            if (subscription.workingDue) {
                subscription.workingDue = false;

                return AppChatListener::onWorking;
            }

            if (subscription.position < length) {
                int offset = subscription.position;
                String newText = text.substring(offset);

                subscription.position = length;

                return appChatListener -> appChatListener.onText(offset, newText);
            }

            subscription.sending = false;

            return null;
        }
    }

    boolean remove(Subscription subscription) {
        synchronized (lock) {
            subscription.closed = true;

            return subscriptions.remove(subscription);
        }
    }

    void replaceText(String newText) {
        synchronized (lock) {
            if (held || newText.contentEquals(text)) {
                return;
            }

            String oldText = text.toString();

            text.setLength(0);
            text.append(newText);

            if (!newText.startsWith(oldText)) {
                for (Subscription subscription : subscriptions) {
                    subscription.position = -1;
                }
            }
        }
    }

    void setRequests(
        List<AppConversationRequest> appConversationRequests, List<AppConversationRequestDTO> newRequests) {

        Set<RequestKey> newRequestKeys = getRequestKeys(appConversationRequests);

        synchronized (lock) {
            if (newRequestKeys.equals(requestKeys)) {
                return;
            }

            requestKeys = newRequestKeys;
            requests = List.copyOf(newRequests);

            for (Subscription subscription : subscriptions) {
                subscription.position = -1;
            }
        }
    }

    @Nullable
    Subscription subscribe(
        AppConversationMessage answer, long userId, AppChatListener appChatListener, Instant now) {

        synchronized (lock) {
            if (closed) {
                return null;
            }

            Subscription subscription = new Subscription(
                appChatListener, new AppConversationMessageDTO(answer), userId, now);

            subscriptions.add(subscription);

            return subscription;
        }
    }

    List<Subscription> takeIdleSubscriptions() {
        synchronized (lock) {
            List<Subscription> idleSubscriptions = new ArrayList<>();

            for (Subscription subscription : subscriptions) {
                if (!subscription.sending) {
                    subscription.sending = true;

                    idleSubscriptions.add(subscription);
                }
            }

            return idleSubscriptions;
        }
    }

    String takeTextToSave(Instant now) {
        synchronized (lock) {
            changed = false;
            lastSaveDate = now;

            return text.toString();
        }
    }

    private boolean appendFiltered(String newText) {
        if (newText.isEmpty()) {
            return false;
        }

        text.append(newText.replace('\u0000', '?'));

        changed = true;

        if (text.length() <= maxLength) {
            return false;
        }

        tooLong = true;

        text.setLength(AppChatTexts.getCutLength(text, maxLength));

        return true;
    }

    private static Set<RequestKey> getRequestKeys(List<AppConversationRequest> appConversationRequests) {
        return appConversationRequests.stream()
            .map(appConversationRequest -> new RequestKey(
                appConversationRequest.getId(), appConversationRequest.getState(),
                appConversationRequest.getDecider()))
            .collect(Collectors.toSet());
    }

    private record RequestKey(
        long id, AppConversationRequestState state, AppConversationRequestDecider decider) {
    }

    static final class Subscription {

        private final AppChatListener appChatListener;
        private boolean closed;
        private Instant lastWorkingDate;
        private final AppConversationMessageDTO message;
        private int position = -1;
        private boolean sending;
        private final long userId;
        private boolean workingDue;

        private Subscription(
            AppChatListener appChatListener, AppConversationMessageDTO message, long userId, Instant subscribedDate) {

            this.appChatListener = appChatListener;
            this.lastWorkingDate = subscribedDate;
            this.message = message;
            this.userId = userId;
        }

        AppChatListener getAppChatListener() {
            return appChatListener;
        }

        long getUserId() {
            return userId;
        }

        private AppConversationMessageDTO toMessage(String text, List<AppConversationRequestDTO> requests) {
            return new AppConversationMessageDTO(
                message.id(), message.role(), message.state(), message.endReason(), text, message.files(),
                requests);
        }
    }
}

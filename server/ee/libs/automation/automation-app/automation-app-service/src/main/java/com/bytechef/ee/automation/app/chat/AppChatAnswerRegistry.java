/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.async.config.AsyncConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatLiveAnswer.Subscription;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatAnswerRegistry {

    private static final Logger log = LoggerFactory.getLogger(AppChatAnswerRegistry.class);

    private static final Duration FORGET_DELAY = Duration.ofMinutes(5);
    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(15);
    private static final Duration HEARTBEAT_TIME_LIMIT = Duration.ofSeconds(60);
    private static final long STREAM_RETRY_AFTER_SECONDS = 5;

    private final Executor appChatExecutor;
    private final AppChatJobStopper appChatJobStopper;
    private final AppConversationMessageReader appConversationMessageReader;
    private final AppConversationService appConversationService;
    private final ApplicationProperties applicationProperties;
    private final Clock clock;
    private final ConcurrentMap<AnswerKey, AppChatLiveAnswer> liveAnswers = new ConcurrentHashMap<>();
    private final ConcurrentMap<Person, Integer> openStreamCounts = new ConcurrentHashMap<>();
    private final AtomicBoolean saving = new AtomicBoolean();

    @Autowired
    @SuppressFBWarnings("EI")
    public AppChatAnswerRegistry(
        @Qualifier(AsyncConfiguration.APP_CHAT_EXECUTOR) Executor appChatExecutor, AppChatJobStopper appChatJobStopper,
        AppConversationMessageReader appConversationMessageReader, AppConversationService appConversationService,
        ApplicationProperties applicationProperties) {

        this(
            appChatExecutor, appChatJobStopper, appConversationMessageReader, appConversationService,
            applicationProperties, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    AppChatAnswerRegistry(
        Executor appChatExecutor, AppChatJobStopper appChatJobStopper,
        AppConversationMessageReader appConversationMessageReader, AppConversationService appConversationService,
        ApplicationProperties applicationProperties, Clock clock) {

        this.appChatExecutor = appChatExecutor;
        this.appChatJobStopper = appChatJobStopper;
        this.appConversationMessageReader = appConversationMessageReader;
        this.appConversationService = appConversationService;
        this.applicationProperties = applicationProperties;
        this.clock = clock;
    }

    public void end(long answerId) {
        AppChatLiveAnswer liveAnswer = liveAnswers.get(AnswerKey.of(answerId));

        if (liveAnswer != null) {
            end(liveAnswer);
        }
    }

    public Optional<String> fetchText(long answerId) {
        return Optional.ofNullable(liveAnswers.get(AnswerKey.of(answerId)))
            .filter(AppChatLiveAnswer::isHeld)
            .map(AppChatLiveAnswer::getText);
    }

    public boolean isTextPending(AppConversationMessage answer) {
        if (answer.getState() != AppConversationMessageState.RUNNING) {
            return false;
        }

        AppChatLiveAnswer liveAnswer = liveAnswers.get(AnswerKey.of(answer.getId()));

        if (liveAnswer != null && liveAnswer.isHeld()) {
            CompletableFuture<Void> textStored = liveAnswer.getTextStored();

            return !textStored.isDone();
        }

        Instant heartbeatDate = answer.getHeartbeatDate() == null
            ? answer.getCreatedDate() : answer.getHeartbeatDate();
        Instant now = Instant.now(clock);

        return heartbeatDate != null && heartbeatDate.isAfter(now.minus(HEARTBEAT_TIME_LIMIT));
    }

    public void letGo(long answerId) {
        AppChatLiveAnswer liveAnswer = liveAnswers.get(AnswerKey.of(answerId));

        if (liveAnswer != null) {
            letGo(liveAnswer);
        }
    }

    public Runnable listen(AppConversationMessage answer, long userId, AppChatListener appChatListener) {
        if (answer.getState() != AppConversationMessageState.RUNNING) {
            appChatListener.onSnapshot(appConversationMessageReader.getMessage(answer));
            appChatListener.onClose();

            return () -> {};
        }

        AnswerKey answerKey = AnswerKey.of(answer.getId());

        takePlace(new Person(answerKey.tenantId(), userId));

        while (true) {
            AppChatLiveAnswer liveAnswer = liveAnswers.computeIfAbsent(
                answerKey, newAnswerKey -> newLiveAnswer(newAnswerKey, answer.getText(), false));

            updateRequests(liveAnswer, answer);

            Subscription subscription = liveAnswer.subscribe(answer, userId, appChatListener, Instant.now(clock));

            if (subscription != null) {
                wake(liveAnswer);

                return () -> remove(liveAnswer, subscription);
            }

            liveAnswers.remove(answerKey, liveAnswer);
        }
    }

    public SseStreamBridge open(long answerId) {
        AppChatLiveAnswer liveAnswer = liveAnswers.compute(
            AnswerKey.of(answerId),
            (answerKey, currentLiveAnswer) -> currentLiveAnswer != null && currentLiveAnswer.hold()
                ? currentLiveAnswer : newLiveAnswer(answerKey, "", true));

        return new AppChatStreamBridge(this, liveAnswer);
    }

    public SseStreamBridge resume(long answerId) {
        AnswerKey answerKey = AnswerKey.of(answerId);

        String text = fetchText(answerId)
            .or(() -> appConversationService.fetchAnswer(answerId)
                .map(AppConversationMessage::getText))
            .orElse("");

        AppChatLiveAnswer liveAnswer = newLiveAnswer(answerKey, text, true);

        AppChatLiveAnswer previousLiveAnswer = liveAnswers.put(answerKey, liveAnswer);

        if (previousLiveAnswer != null) {
            close(previousLiveAnswer, null);
        }

        return new AppChatStreamBridge(this, liveAnswer);
    }

    public void save(long answerId) {
        AppChatLiveAnswer liveAnswer = liveAnswers.get(AnswerKey.of(answerId));

        if (liveAnswer != null && liveAnswer.isHeld()) {
            liveAnswer.appendRest();

            save(liveAnswer);
        }
    }

    @Scheduled(fixedDelayString = "${bytechef.app.chat.save-interval:2s}")
    public void saveTexts() {
        if (liveAnswers.isEmpty() || !saving.compareAndSet(false, true)) {
            return;
        }

        try {
            appChatExecutor.execute(() -> {
                try {
                    updateLiveAnswers();
                } finally {
                    saving.set(false);
                }
            });
        } catch (RuntimeException runtimeException) {
            saving.set(false);

            throw runtimeException;
        }
    }

    public void showRequests(long answerId) {
        AppChatLiveAnswer liveAnswer = liveAnswers.get(AnswerKey.of(answerId));

        if (liveAnswer == null) {
            return;
        }

        if (liveAnswer.isHeld()) {
            appConversationService.fetchAnswer(answerId)
                .ifPresent(answer -> updateRequests(liveAnswer, answer));
        } else {
            updateReadAnswer(liveAnswer);
        }

        wake(liveAnswer);
    }

    @EventListener(ContextClosedEvent.class)
    public void stop() {
        for (AppChatLiveAnswer liveAnswer : liveAnswers.values()) {
            try {
                TenantContext.runWithTenantId(liveAnswer.getTenantId(), () -> {
                    if (liveAnswer.isHeld()) {
                        save(liveAnswer);
                    }
                });
            } catch (RuntimeException runtimeException) {
                log.warn("Could not store the text of answer {}", liveAnswer.getAnswerId(), runtimeException);
            }

            close(liveAnswer, null);
        }
    }

    public CompletableFuture<Void> whenTextIsStored(AppConversationMessage answer) {
        if (!isTextPending(answer)) {
            return CompletableFuture.completedFuture(null);
        }

        AppChatLiveAnswer liveAnswer = liveAnswers.get(AnswerKey.of(answer.getId()));
        ApplicationProperties.App.Chat chat = getChatProperties();
        Duration saveInterval = chat.getSaveInterval();

        CompletableFuture<Void> textStored = new CompletableFuture<>();

        if (liveAnswer != null && liveAnswer.isHeld()) {
            CompletableFuture<Void> liveTextStored = liveAnswer.getTextStored();

            textStored = liveTextStored.copy();
        }

        return textStored.completeOnTimeout(null, saveInterval.toMillis(), TimeUnit.MILLISECONDS);
    }

    void append(AppChatLiveAnswer liveAnswer, String text) {
        boolean becameTooLong = liveAnswer.append(text);

        wake(liveAnswer);

        if (becameTooLong) {
            stopTooLong(liveAnswer);
        }
    }

    void completeText(AppChatLiveAnswer liveAnswer) {
        boolean becameTooLong = liveAnswer.appendRest();

        wake(liveAnswer);

        if (becameTooLong) {
            stopTooLong(liveAnswer);
        }

        execute(liveAnswer, () -> {
            CompletableFuture<Void> textStored = liveAnswer.getTextStored();

            try {
                save(liveAnswer);
            } finally {
                textStored.complete(null);
            }
        });
    }

    void pauseText(AppChatLiveAnswer liveAnswer) {
        boolean becameTooLong = liveAnswer.appendRest();

        liveAnswer.appendPause();
        liveAnswer.markPaused();

        wake(liveAnswer);

        if (becameTooLong) {
            stopTooLong(liveAnswer);
        }

        execute(liveAnswer, () -> {
            CompletableFuture<Void> textStored = liveAnswer.getTextStored();

            try {
                savePaused(liveAnswer);

                letGo(liveAnswer);
            } finally {
                textStored.complete(null);
            }
        });
    }

    private void close(AppChatLiveAnswer liveAnswer, @Nullable AppConversationMessageDTO end) {
        liveAnswer.close(end);

        liveAnswers.remove(new AnswerKey(liveAnswer.getTenantId(), liveAnswer.getAnswerId()), liveAnswer);

        wake(liveAnswer);
    }

    private void end(AppChatLiveAnswer liveAnswer) {
        appConversationService.fetchAnswer(liveAnswer.getAnswerId())
            .ifPresentOrElse(answer -> {
                if (answer.getState() != AppConversationMessageState.RUNNING) {
                    close(liveAnswer, appConversationMessageReader.getMessage(answer));
                }
            }, () -> close(liveAnswer, null));
    }

    private void execute(AppChatLiveAnswer liveAnswer, Runnable runnable) {
        appChatExecutor.execute(() -> {
            try {
                TenantContext.runWithTenantId(liveAnswer.getTenantId(), runnable::run);
            } catch (RuntimeException runtimeException) {
                log.warn("Could not handle the text of answer {}", liveAnswer.getAnswerId(), runtimeException);
            }
        });
    }

    private ApplicationProperties.App.Chat getChatProperties() {
        ApplicationProperties.App app = applicationProperties.getApp();

        return app.getChat();
    }

    private void letGo(AppChatLiveAnswer liveAnswer) {
        liveAnswer.letGo();

        updateReadAnswer(liveAnswer);

        wake(liveAnswer);
    }

    private AppChatLiveAnswer newLiveAnswer(AnswerKey answerKey, String text, boolean held) {
        ApplicationProperties.App.Chat chat = getChatProperties();

        return new AppChatLiveAnswer(
            answerKey.tenantId(), answerKey.answerId(), text, held, Math.max(1, chat.getMaxAnswerLength()),
            Instant.now(clock));
    }

    private void remove(AppChatLiveAnswer liveAnswer, Subscription subscription) {
        if (liveAnswer.remove(subscription)) {
            Person person = new Person(liveAnswer.getTenantId(), subscription.getUserId());

            openStreamCounts.computeIfPresent(
                person, (currentPerson, openStreamCount) -> openStreamCount == 1 ? null : openStreamCount - 1);
        }
    }

    private boolean save(AppChatLiveAnswer liveAnswer) {
        return save(liveAnswer, appConversationService::updateText);
    }

    private boolean save(AppChatLiveAnswer liveAnswer, TextUpdate textUpdate) {
        Lock saveLock = liveAnswer.getSaveLock();

        saveLock.lock();

        try {
            Instant now = Instant.now(clock);

            return textUpdate.update(liveAnswer.getAnswerId(), liveAnswer.takeTextToSave(now), now);
        } catch (RuntimeException runtimeException) {
            liveAnswer.markChanged();

            throw runtimeException;
        } finally {
            saveLock.unlock();
        }
    }

    private void savePaused(AppChatLiveAnswer liveAnswer) {
        save(liveAnswer, appConversationService::updatePausedText);
    }

    private void send(AppChatLiveAnswer liveAnswer, Subscription subscription) {
        AppChatListener appChatListener = subscription.getAppChatListener();

        try {
            Consumer<AppChatListener> delivery = liveAnswer.nextDelivery(subscription);

            while (delivery != null) {
                delivery.accept(appChatListener);

                delivery = liveAnswer.nextDelivery(subscription);
            }
        } catch (RuntimeException runtimeException) {
            log.debug("A reader of answer {} is gone", liveAnswer.getAnswerId(), runtimeException);

            remove(liveAnswer, subscription);

            return;
        }

        if (liveAnswer.isClosed(subscription)) {
            remove(liveAnswer, subscription);
        }
    }

    private void stopTooLong(AppChatLiveAnswer liveAnswer) {
        execute(liveAnswer, () -> {
            long answerId = liveAnswer.getAnswerId();

            appConversationService.updateEndReason(answerId, AppConversationEndReason.TOO_LONG);

            appConversationService.fetchAnswer(answerId)
                .map(AppConversationMessage::getJobId)
                .ifPresent(appChatJobStopper::stop);
        });
    }

    private void takePlace(Person person) {
        ApplicationProperties.App.Chat chat = getChatProperties();

        openStreamCounts.compute(person, (currentPerson, openStreamCount) -> {
            int newOpenStreamCount = openStreamCount == null ? 1 : openStreamCount + 1;

            if (newOpenStreamCount > chat.getMaxOpenStreams()) {
                throw new AppCallLimitExceededException(
                    "Too many chats are open, try again later", STREAM_RETRY_AFTER_SECONDS);
            }

            return newOpenStreamCount;
        });
    }

    private void updateHeldAnswer(AppChatLiveAnswer liveAnswer, Instant now) {
        ApplicationProperties.App.Chat chat = getChatProperties();
        Instant openedDate = liveAnswer.getOpenedDate();
        CompletableFuture<Void> textStored = liveAnswer.getTextStored();

        Duration answerTimeLimit = chat.getAnswerTimeLimit();

        Instant forgetDate = openedDate.plus(answerTimeLimit.plus(FORGET_DELAY));

        if (now.isAfter(forgetDate)) {
            close(liveAnswer, null);
        } else if (liveAnswer.isPaused()) {
            savePaused(liveAnswer);

            letGo(liveAnswer);
        } else if (liveAnswer.isSaveDue(now, HEARTBEAT_INTERVAL)) {
            if (!save(liveAnswer)) {
                end(liveAnswer);
            }
        } else if (textStored.isDone()) {
            end(liveAnswer);
        }
    }

    private void updateLiveAnswer(AppChatLiveAnswer liveAnswer, Instant now) {
        if (liveAnswer.isHeld()) {
            updateHeldAnswer(liveAnswer, now);
        } else if (liveAnswer.closeUnused()) {
            close(liveAnswer, null);
        } else {
            updateReadAnswer(liveAnswer);
        }

        liveAnswer.markWorkingDue(now);

        wake(liveAnswer);
    }

    private void updateLiveAnswers() {
        for (AppChatLiveAnswer liveAnswer : liveAnswers.values()) {
            try {
                TenantContext.runWithTenantId(
                    liveAnswer.getTenantId(), () -> updateLiveAnswer(liveAnswer, Instant.now(clock)));
            } catch (RuntimeException runtimeException) {
                log.warn(
                    "Could not store or read the text of answer {}", liveAnswer.getAnswerId(), runtimeException);
            }
        }
    }

    private void updateReadAnswer(AppChatLiveAnswer liveAnswer) {
        AppConversationMessage answer = appConversationService.fetchAnswer(liveAnswer.getAnswerId())
            .orElse(null);

        if (answer == null) {
            close(liveAnswer, null);
        } else if (answer.getState() == AppConversationMessageState.RUNNING) {
            liveAnswer.replaceText(answer.getText());

            updateRequests(liveAnswer, answer);
        } else {
            close(liveAnswer, appConversationMessageReader.getMessage(answer));
        }
    }

    private void updateRequests(AppChatLiveAnswer liveAnswer, AppConversationMessage answer) {
        List<AppConversationRequest> appConversationRequests = appConversationMessageReader.getStoredRequests(answer);

        if (!liveAnswer.hasRequests(appConversationRequests)) {
            liveAnswer.setRequests(
                appConversationRequests, appConversationMessageReader.toRequests(answer, appConversationRequests));
        }
    }

    private void wake(AppChatLiveAnswer liveAnswer) {
        for (Subscription subscription : liveAnswer.takeIdleSubscriptions()) {
            appChatExecutor.execute(() -> send(liveAnswer, subscription));
        }
    }

    private record AnswerKey(String tenantId, long answerId) {

        static AnswerKey of(long answerId) {
            return new AnswerKey(TenantContext.getCurrentTenantId(), answerId);
        }
    }

    private record Person(String tenantId, long userId) {
    }

    @FunctionalInterface
    private interface TextUpdate {

        boolean update(long answerId, String text, Instant heartbeatDate);
    }
}

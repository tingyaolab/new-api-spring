package com.tingyao.ai.newapi.domain.task;

import java.security.SecureRandom;

/** Generates public IDs so upstream task identifiers never reach API clients. */
public final class TaskIdGenerator {
    private static final char[] ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private TaskIdGenerator() {
    }

    public static String generate() {
        StringBuilder taskId = new StringBuilder("task_");
        for (int index = 0; index < 32; index++) {
            taskId.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return taskId.toString();
    }
}

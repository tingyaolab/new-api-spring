package com.tingyao.ai.newapi.support.util;

public final class ClientAbortDetector {

    private static final String CLIENT_DISCONNECTED_PREFIX = "client disconnected: ";

    private ClientAbortDetector() {
    }

    public static boolean isClientAbort(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (matchesClientAbort(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    public static String resolveAbortReason(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && !message.isBlank()) {
                return message;
            }
            current = current.getCause();
        }
        return exception.getClass().getSimpleName();
    }

    public static String buildClientDisconnectedReason(Throwable exception) {
        return CLIENT_DISCONNECTED_PREFIX + resolveAbortReason(exception);
    }

    private static boolean matchesClientAbort(Throwable exception) {
        String exceptionName = exception.getClass().getName().toLowerCase();
        if (exceptionName.contains("clientabortexception")) {
            return true;
        }

        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return false;
        }

        String normalizedMessage = message.toLowerCase();
        return normalizedMessage.contains("broken pipe")
                || normalizedMessage.contains("connection reset")
                || normalizedMessage.contains("connection abort")
                || normalizedMessage.contains("forcibly closed")
                || normalizedMessage.contains("an established connection was aborted")
                || message.contains("中止了一个已建立的连接")
                || message.contains("强迫关闭了一个现有的连接");
    }
}

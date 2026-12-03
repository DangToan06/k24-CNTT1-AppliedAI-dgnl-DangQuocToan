package vn.rikkei.jobmatch.ai;

class InvalidAiOutputException extends RuntimeException {

    InvalidAiOutputException(String message) {
        super(message);
    }

    InvalidAiOutputException(String message, Throwable cause) {
        super(message, cause);
    }
}

package edu.course.minispring.exception;

/** Framework errors carry a stable code, readable context and an optional original cause. */
public class MiniSpringException extends RuntimeException {
    private final ErrorCode code;

    public MiniSpringException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public MiniSpringException(ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }
}

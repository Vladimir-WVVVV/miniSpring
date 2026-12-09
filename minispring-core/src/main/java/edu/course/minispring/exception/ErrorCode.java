package edu.course.minispring.exception;

/** Stable framework failure categories; no failure handling is implemented here. Owner: A. */
public enum ErrorCode {
    INVALID_STATE,
    DUPLICATE_BEAN,
    BEAN_NOT_FOUND,
    AMBIGUOUS_BEAN,
    TYPE_MISMATCH,
    INVALID_BEAN_DEFINITION,
    CIRCULAR_DEPENDENCY,
    BEAN_CREATION_FAILED,
    LIFECYCLE_FAILED,
    AOP_CONFIGURATION_ERROR
}

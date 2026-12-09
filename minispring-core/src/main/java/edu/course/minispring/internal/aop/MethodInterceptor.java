package edu.course.minispring.internal.aop;

/** Interceptor contract only. Logging and timing implementations belong to C. */
public interface MethodInterceptor {
    Object invoke(MethodInvocation invocation) throws Throwable;
}

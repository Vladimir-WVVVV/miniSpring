package edu.course.minispring.internal.aop;

import java.lang.reflect.Method;

/** One new invocation context per proxy call. Owner: C. */
public interface MethodInvocation {
    Object getTarget();

    /** The corresponding public implementation method. */
    Method getMethod();

    Object[] getArguments();

    /** Advance the chain and eventually invoke the target once; preserve the original cause. */
    Object proceed() throws Throwable;
}

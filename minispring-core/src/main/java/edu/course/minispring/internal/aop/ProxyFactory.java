package edu.course.minispring.internal.aop;

/** Internal A/B/C integration seam. Implementation belongs to C. */
public interface ProxyFactory {
    /** Return the original target if no enhancement is required, otherwise a JDK interface proxy. */
    Object createProxyIfNeeded(Object initializedTarget);
}

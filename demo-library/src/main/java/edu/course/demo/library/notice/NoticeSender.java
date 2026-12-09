package edu.course.demo.library.notice;

/** Library-local notification contract, implemented by email and SMS later. Owner: E. */
public interface NoticeSender {
    void send(String recipient, String message);
}

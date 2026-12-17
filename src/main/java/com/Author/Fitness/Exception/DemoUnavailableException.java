package com.Author.Fitness.Exception;

public class DemoUnavailableException extends RuntimeException {

    public DemoUnavailableException(Throwable cause) {
        super("Demo rate limiter unavailable", cause);
    }
}
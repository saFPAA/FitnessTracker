package com.Author.Fitness.Exception;

public class InvalidActionTokenException extends RuntimeException {

    public InvalidActionTokenException() {
        super("Ссылка недействительна или срок её действия истёк");
    }
}
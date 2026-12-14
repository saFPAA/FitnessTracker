package com.Author.Fitness.Exception;

public class InvalidEmailCodeException extends RuntimeException {
    public InvalidEmailCodeException() {
        super("Код неверный или истёк. Проверьте последнее письмо или запросите новый код.");
    }
}

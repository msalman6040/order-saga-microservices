package com.salman.saga.order;

import java.util.UUID;

class InvalidOrderException extends RuntimeException {
    InvalidOrderException(String message) {
        super(message);
    }
}

class OrderNotFoundException extends RuntimeException {
    OrderNotFoundException(UUID id) {
        super("Order " + id + " not found");
    }
}

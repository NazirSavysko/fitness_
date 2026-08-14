package com.fitness.auth.api;

public enum ApplicationRole {
    USER,
    TRAINER,
    ADMIN;

    public String authority() {
        return "ROLE_" + name();
    }
}

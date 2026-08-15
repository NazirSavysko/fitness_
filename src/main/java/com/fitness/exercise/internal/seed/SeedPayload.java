package com.fitness.exercise.internal.seed;

record SeedPayload(byte[] content, String contentType) {

    SeedPayload {
        content = content.clone();
    }

    @Override
    public byte[] content() {
        return content.clone();
    }
}

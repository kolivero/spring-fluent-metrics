package io.github.kolivero.fluentmetrics.sample;

/** Proof that an order was paid. */
public record Receipt(String provider, int items) {}

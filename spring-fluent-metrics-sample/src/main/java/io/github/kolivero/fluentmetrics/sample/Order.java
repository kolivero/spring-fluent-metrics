package io.github.kolivero.fluentmetrics.sample;

/** An order request: where it comes from and how many items it holds. */
public record Order(String region, int items) {}

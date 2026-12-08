package com.group6.horizon.market.dto;

/**
 * One price in a series (F7).
 *
 * @param time Unix seconds
 * @param price decimal string, as {@code Price} in docs/openapi.yaml
 */
public record PricePoint(long time, String price) {}

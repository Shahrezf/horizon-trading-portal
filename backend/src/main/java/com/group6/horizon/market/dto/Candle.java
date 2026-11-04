package com.group6.horizon.market.dto;

/**
 * One OHLC candle.
 *
 * @param time candle open time in Unix seconds
 */
public record Candle(long time, String open, String high, String low, String close) {}

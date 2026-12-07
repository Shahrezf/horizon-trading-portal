package com.group6.horizon.portfolio.dto;

import java.time.LocalDate;
import java.util.List;

/** docs/openapi.yaml PortfolioHistory: total value at the end of each day, oldest first. */
public record PortfolioHistory(List<Point> points) {

  public record Point(LocalDate date, String value) {}
}

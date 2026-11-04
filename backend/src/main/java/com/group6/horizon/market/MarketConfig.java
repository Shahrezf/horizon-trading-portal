package com.group6.horizon.market;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CoinGeckoProperties.class)
class MarketConfig {}

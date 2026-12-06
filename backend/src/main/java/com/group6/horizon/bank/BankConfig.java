package com.group6.horizon.bank;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling // BankingSettler
@EnableConfigurationProperties({AlpacaProperties.class, UnitProperties.class})
class BankConfig {}

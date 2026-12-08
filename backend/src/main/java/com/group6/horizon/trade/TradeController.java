package com.group6.horizon.trade;

import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.trade.ConversionService.ConversionResult;
import com.group6.horizon.trade.TradeService.TradeResult;
import com.group6.horizon.trade.dto.ConversionPreview;
import com.group6.horizon.trade.dto.ConversionReceipt;
import com.group6.horizon.trade.dto.ConversionRequest;
import com.group6.horizon.trade.dto.TradePage;
import com.group6.horizon.trade.dto.TradePreview;
import com.group6.horizon.trade.dto.TradeReceipt;
import com.group6.horizon.trade.dto.TradeRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Trade endpoints from docs/openapi.yaml (FR-06 to FR-08). The user always comes from the session;
 * the price always comes from the backend.
 */
@RestController
@RequestMapping("/api/v1/trades")
public class TradeController {

  private final TradeService trades;
  private final ConversionService conversions;

  public TradeController(TradeService trades, ConversionService conversions) {
    this.trades = trades;
    this.conversions = conversions;
  }

  /** Conversion review (F8): what converting would do now. */
  @PostMapping("/convert/preview")
  public ConversionPreview previewConversion(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ConversionRequest body) {
    return conversions.preview(UUID.fromString(jwt.getSubject()), body);
  }

  /** Converts one coin to another (F8). 201 when new, 200 when the key is replayed. */
  @PostMapping("/convert")
  public ResponseEntity<ConversionReceipt> convert(
      @AuthenticationPrincipal Jwt jwt,
      @RequestHeader("Idempotency-Key") UUID idempotencyKey,
      @Valid @RequestBody ConversionRequest body,
      HttpServletRequest request) {
    ConversionResult result =
        conversions.execute(
            UUID.fromString(jwt.getSubject()), idempotencyKey, body, ClientInfo.from(request).ip());
    return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(result.receipt());
  }

  @GetMapping("/conversions/{conversionId}")
  public ConversionReceipt getConversion(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversionId) {
    return conversions.get(UUID.fromString(jwt.getSubject()), conversionId);
  }

  @PostMapping("/preview")
  public TradePreview preview(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TradeRequest body) {
    return trades.preview(UUID.fromString(jwt.getSubject()), body);
  }

  /** 201 for a new trade, 200 when the same Idempotency-Key is replayed (TC025). */
  @PostMapping
  public ResponseEntity<TradeReceipt> execute(
      @AuthenticationPrincipal Jwt jwt,
      @RequestHeader("Idempotency-Key") UUID idempotencyKey,
      @Valid @RequestBody TradeRequest body,
      HttpServletRequest request) {
    TradeResult result =
        trades.execute(
            UUID.fromString(jwt.getSubject()), idempotencyKey, body, ClientInfo.from(request).ip());
    return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(result.receipt());
  }

  @GetMapping
  public TradePage list(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return trades.list(UUID.fromString(jwt.getSubject()), page, size);
  }

  @GetMapping("/{tradeId}")
  public TradeReceipt get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tradeId) {
    return trades.get(UUID.fromString(jwt.getSubject()), tradeId);
  }
}

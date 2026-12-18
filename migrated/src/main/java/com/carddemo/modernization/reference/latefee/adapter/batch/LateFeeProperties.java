package com.carddemo.modernization.reference.latefee.adapter.batch;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bound from {@code latefee.*}; values are decimal strings, parsed exactly. */
@ConfigurationProperties("latefee")
public record LateFeeProperties(BigDecimal monthlyRate, BigDecimal minimumFee, BigDecimal maximumFee, int graceDays) {
}

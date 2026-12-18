package com.carddemo.modernization.dateinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.platform.cobol.PicNumber;
import java.math.BigDecimal;

/**
 * MQ-MSG-COUNT PIC 9(09) (CODATE01.cbl:54), incremented after each answered request (CODATE01.cbl:324) and never
 * read. The legacy field has no VALUE clause, so its starting content is undefined; the migrated count starts at
 * zero (deviation, see the slice notes). ADD without ON SIZE ERROR keeps the low-order nine digits.
 */
@BusinessRule("BR-CODATE01-017")
public record DateInquiryMessageCount(Money value) {

    public static final PicNumber PIC = PicNumber.of("9(09)");

    public static DateInquiryMessageCount start() {
        return new DateInquiryMessageCount(Money.zero(PIC));
    }

    public DateInquiryMessageCount next() {
        return new DateInquiryMessageCount(PIC.store(value.amount().add(BigDecimal.ONE), CobolRounding.TRUNCATION));
    }

    public long asLong() {
        return value.amount().longValueExact();
    }
}

package com.ap10er.tracker.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PriceParserTest {

    @Test
    void parsesCommaDecimal() {
        assertThat(PriceParser.parse("302,50 BYN")).isEqualByComparingTo(new BigDecimal("302.50"));
    }

    @Test
    void parsesThousandsWithDecimal() {
        assertThat(PriceParser.parse("1 234,56 BYN")).isEqualByComparingTo(new BigDecimal("1234.56"));
        assertThat(PriceParser.parse("1\u00A0234,56 BYN")).isEqualByComparingTo(new BigDecimal("1234.56"));
    }

    @Test
    void parsesThousandsWithoutDecimal() {
        assertThat(PriceParser.parse("1 234 BYN")).isEqualByComparingTo(new BigDecimal("1234.00"));
        assertThat(PriceParser.parse("1 234 \u01C3")).isEqualByComparingTo(new BigDecimal("1234.00"));
    }

    @Test
    void parsesPlainIntegerAndDecimal() {
        assertThat(PriceParser.parse("590")).isEqualByComparingTo(new BigDecimal("590.00"));
        assertThat(PriceParser.parse("12,5")).isEqualByComparingTo(new BigDecimal("12.50"));
    }

    @Test
    void parsesPriceFromMixedText() {
        assertThat(PriceParser.parse("Цена 302,50 BYN")).isEqualByComparingTo(new BigDecimal("302.50"));
    }

    @Test
    void returnsNullWhenNoDigits() {
        assertThat(PriceParser.parse("Нет в наличии")).isNull();
        assertThat(PriceParser.parse(null)).isNull();
    }
}
